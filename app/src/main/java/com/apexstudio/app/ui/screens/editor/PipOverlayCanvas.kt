package com.apexstudio.app.ui.screens.editor

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.transform.ClipGuideLine
import com.apexstudio.app.domain.model.transform.FreeClipTransform
import com.apexstudio.app.domain.model.transform.evaluateSnaps
import com.apexstudio.app.domain.model.transform.persistFreeTransformToClip
import com.apexstudio.app.data.effect.VideoCropGlEffect
import com.apexstudio.app.data.effect.WorkspaceEffectGlEffect
import com.apexstudio.app.domain.model.OverlayBlend
import com.apexstudio.app.domain.model.croppedOverlayAspect
import com.apexstudio.app.presentation.viewmodel.MediaClipPipScale
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.roundToInt

/**
 * Aspect (width / height) of the PiP overlay box, used ONLY as the legacy
 * fallback. Real overlays use their own [MediaClip.overlayAspect]
 * (intrinsic media aspect), so a portrait photo is never stretched into
 * a 16:9 box. The export GL effect uses the same per-clip aspect.
 */
const val PIP_BOX_ASPECT = 16f / 9f

private val STILL_IMAGE_EXTENSIONS = setOf(
    "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "tif", "tiff"
)
private val VIDEO_FILE_EXTENSIONS = setOf(
    "mp4", "m4v", "mov", "webm", "mkv", "avi", "3gp", "ts", "mpeg", "mpg", "ogv", "m2ts", "mts"
)

/** Filename fallback only; opaque content URIs are never inferred from their path/query. */
private fun uriFilenameForKind(uri: String): String? =
    runCatching { Uri.parse(uri) }.getOrNull()?.let { parsed ->
        if (parsed.scheme?.lowercase() in setOf("file", "http", "https")) parsed.lastPathSegment else null
    }

private fun extensionOf(filename: String?): String? = filename
    ?.substringBefore('?')
    ?.substringBefore('#')
    ?.substringAfterLast('.', "")
    ?.lowercase()

internal fun MediaClip.videoExtension(): String? {
    val uriExtension = extensionOf(uriFilenameForKind(uri)).orEmpty()
    val nameExtension = extensionOf(name).orEmpty()
    return when {
        uriExtension in VIDEO_FILE_EXTENSIONS -> uriExtension
        nameExtension in VIDEO_FILE_EXTENSIONS -> nameExtension
        else -> null
    }
}

internal fun MediaClip.imageExtension(): String? {
    // A video extension wins over a stray image segment; never let a
    // video-only name look like a photo.
    if (videoExtension() != null) return null
    val uriExtension = extensionOf(uriFilenameForKind(uri)).orEmpty()
    val nameExtension = extensionOf(name).orEmpty()
    return when {
        uriExtension in STILL_IMAGE_EXTENSIONS -> uriExtension
        nameExtension in STILL_IMAGE_EXTENSIONS -> nameExtension
        else -> null
    }
}

/**
 * True when the URI or clip name carries an unambiguous still-image
 * extension. Replaces the old helper (kept as the canonical name) so the
 * preview and the probe hints share one classification.
 */
internal fun MediaClip.hasKnownStillImageFilename(): Boolean = imageExtension() != null

/** True when the URI or clip name carries an unambiguous video extension. */
internal fun MediaClip.hasKnownVideoFilename(): Boolean = videoExtension() != null

/** True when the URI or clip name carries an unambiguous still-image extension. */
internal fun MediaClip.hasKnownImageFilename(): Boolean = imageExtension() != null

/**
 * Fill overlay probe gaps from the filename. The probe is authoritative when
 * it answers; this only supplies the common case where the retriever/MIME/
 * display name cannot answer but the URI (or picker name) has a recognizable
 * extension. A definite probe always wins, so a corrected re-probe still
 * overrides a filename guess.
 */
internal fun effectiveOverlayVideoHints(
    clips: List<MediaClip>,
    probed: Map<String, Boolean>
): Map<String, Boolean> {
    if (clips.isEmpty()) return probed
    val result = LinkedHashMap<String, Boolean>(probed)
    clips.forEach { clip ->
        if (result.containsKey(clip.id)) return@forEach
        when {
            clip.hasKnownVideoFilename() -> result[clip.id] = true
            clip.hasKnownImageFilename() -> result[clip.id] = false
        }
    }
    return result
}

/** Use the same TextureView-backed player surface as the main preview. */
internal fun createOverlayPlayerView(
    context: android.content.Context,
    player: ExoPlayer?
): PlayerView = (android.view.LayoutInflater.from(context)
    .inflate(com.apexstudio.app.R.layout.view_player, null) as PlayerView).apply {
    useController = false
    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
    this.player = player
}

/**
 * Effective (resolved) overlay transform at a moment in time.
 *
 * - No keyframes: the persisted PiP values (pipX / pipY / pipScale /
 *   pipRotationDeg / pipOpacity).
 * - Keyframes present: the interpolated keyframe values, which for
 *   overlays are ABSOLUTE overlay transforms (translateX = pipX,
 *   translateY = pipY, scale = pipScale, ...). Preview and export
 *   resolve the same numbers, so WYSIWYG holds.
 */
private data class EffOverlayTransform(
    val x: Float,
    val y: Float,
    val scale: Float,
    val rotationDeg: Float,
    val opacity: Float
)

/**
 * Exponential (damped) move toward a target. Used to make overlay drag
 * slow and smooth (no teleport/jitter): each frame the current position is
 * lerped part-way toward the drag target by [alpha] (0 = frozen, 1 = instant).
 * Pure function — safe to unit test. Callers apply the result inside
 * [clampOverlayCenter] so the overlay stays within the frame.
 */
internal fun smoothLerp(current: Float, target: Float, alpha: Float): Float =
    current + (target - current) * alpha.coerceIn(0f, 1f)

/** Safe normalized center range for an overlay's rotated bounding box. */
internal fun overlayCenterBounds(
    canvasWpx: Float,
    canvasHpx: Float,
    boxWpx: Float,
    boxHpx: Float,
    rotationDeg: Float,
): Pair<Pair<Float, Float>, Pair<Float, Float>> {
    val radians = Math.toRadians(rotationDeg.toDouble())
    val cosAbs = kotlin.math.abs(cos(radians).toFloat())
    val sinAbs = kotlin.math.abs(sin(radians).toFloat())
    val halfW = (boxWpx * cosAbs + boxHpx * sinAbs) / 2f
    val halfH = (boxWpx * sinAbs + boxHpx * cosAbs) / 2f
    // Prince, 21 Dec 2026: zoomed-in overlay frame ke andar clip ho,
    // bahar gayeb. Small overlay: centre inset keeps the whole rotated
    // box inside the frame. Oversized (zoomed) overlay: inset > 0.5
    // flips the range so the centre can pan while the box always
    // covers the frame — the overflow is clipped by the canvas, never
    // drawn over the editor header/timeline.
    val xInset = halfW / canvasWpx.coerceAtLeast(1f)
    val yInset = halfH / canvasHpx.coerceAtLeast(1f)
    return (minOf(xInset, 1f - xInset) to maxOf(xInset, 1f - xInset)) to
        (minOf(yInset, 1f - yInset) to maxOf(yInset, 1f - yInset))
}

internal fun clampOverlayCenter(
    x: Float,
    y: Float,
    canvasWpx: Float,
    canvasHpx: Float,
    boxWpx: Float,
    boxHpx: Float,
    rotationDeg: Float,
): Pair<Float, Float> {
    val (xBounds, yBounds) = overlayCenterBounds(canvasWpx, canvasHpx, boxWpx, boxHpx, rotationDeg)
    return x.coerceIn(xBounds.first, xBounds.second) to
        y.coerceIn(yBounds.first, yBounds.second)
}

/**
 * Largest scale that keeps the rotated overlay fully inside the frame at
 * a center. Analytic, not binary search: the old search accepted any
 * scale whose center bounds collapsed to 0.5..0.5, so a portrait overlay
 * taller than the landscape frame "fit" at any scale and drew above and
 * below the video frame (Prince, 17 Dec 2026).
 */
internal fun maxOverlayScaleAtCenter(
    clip: MediaClip,
    canvasWpx: Float,
    canvasHpx: Float,
    centerX: Float,
    centerY: Float,
    rotationDeg: Float,
): Float {
    val aspect = croppedOverlayAspect(clip.overlayAspect, clip.videoCrop)
        .takeIf { it.isFinite() && it > 0f } ?: (16f / 9f)
    val radians = Math.toRadians(rotationDeg.toDouble())
    val cosAbs = kotlin.math.abs(cos(radians).toFloat())
    val sinAbs = kotlin.math.abs(sin(radians).toFloat())
    // Box w = canvasW*scale, h = w/aspect. Rotated bbox half extents:
    // halfW = w/2*(cos + sin/aspect), halfH = w/2*(sin + cos/aspect).
    val halfWPerScale = canvasWpx / 2f * (cosAbs + sinAbs / aspect)
    val halfHPerScale = canvasWpx / 2f * (sinAbs + cosAbs / aspect)
    val roomX = minOf(centerX, 1f - centerX).coerceAtLeast(0f) * canvasWpx
    val roomY = minOf(centerY, 1f - centerY).coerceAtLeast(0f) * canvasHpx
    val byWidth = if (halfWPerScale > 0f) roomX / halfWPerScale else MediaClipPipScale.MAX
    val byHeight = if (halfHPerScale > 0f) roomY / halfHPerScale else MediaClipPipScale.MAX
    return minOf(byWidth, byHeight, MediaClipPipScale.MAX).coerceAtLeast(0.01f)
}

/** Scale clamped to the frame fit; fit may legitimately be below MIN. */
internal fun frameFitScale(scale: Float, fitMax: Float): Float =
    scale.coerceIn(minOf(MediaClipPipScale.MIN, fitMax), fitMax.coerceAtLeast(0.01f))

/** Overlay box size in px: w = canvasWpx * scale, h = w / overlayAspect. */
internal fun pipBoxSizePx(clip: MediaClip, canvasWpx: Float, scale: Float): Pair<Float, Float> {
    val aspect = croppedOverlayAspect(clip.overlayAspect, clip.videoCrop)
        .takeIf { it.isFinite() && it > 0f } ?: (16f / 9f)
    val w = canvasWpx * scale
    return w to (w / aspect)
}

/**
 * User zoom range for pinch/resize (Prince, 21 Dec 2026: "overlay andar
 * zoom in zoom out bhi ho"). Zoom may pass the frame-fit size; the
 * canvas clips the overflow at the frame edge and the centre clamp
 * keeps it pannable. MAX matches the export widthFraction cap
 * (MediaClipPipScale.MIN..MediaClipPipScale.MAX = 0.05..10.0), so preview = export.
 */
internal fun overlayZoomScale(scale: Float): Float =
    scale.coerceIn(MediaClipPipScale.MIN, MediaClipPipScale.MAX)

private fun effectiveOverlayTransform(clip: MediaClip, timeMs: Long): EffOverlayTransform {
    val base = if (clip.keyframes.keyframes.isEmpty()) {
        EffOverlayTransform(
            clip.pipX, clip.pipY, clip.pipScale, clip.pipRotationDeg, clip.pipOpacity
        )
    } else {
        val t = clip.keyframes.interpolateAt(timeMs)
        val safeScale = t.scale.coerceIn(MediaClipPipScale.MIN, MediaClipPipScale.MAX)
        val centerRange = MediaClipPipScale.centerBoundsForScale(safeScale)
        EffOverlayTransform(
            x = t.translateX.coerceIn(centerRange),
            y = t.translateY.coerceIn(centerRange),
            scale = safeScale,
            rotationDeg = t.rotationDeg,
            opacity = t.opacity.coerceIn(0f, 1f)
        )
    }
    // Fixed-preset clip animation composes ON TOP (Prince, 10 Dec
    // 2026): the export's PipOverlayGlEffect samples the same helper
    // with the same composition rules, so the overlay animates
    // identically on both sides. Previously the preset was persisted
    // on the overlay but rendered by NEITHER side.
    val preset = com.apexstudio.app.data.animation.ClipAnimationSampling.sample(
        clip.clipAnimation,
        clip.timelineOffsetMs,
        clip.timelineOffsetMs + clip.overlayTimelineDurationMs(),
        timeMs
    ) ?: return base
    val finalScale = (base.scale * preset.scale).coerceIn(MediaClipPipScale.MIN, MediaClipPipScale.MAX)
    val finalCenterRange = MediaClipPipScale.centerBoundsForScale(finalScale)
    return EffOverlayTransform(
        x = (base.x + preset.translateX).coerceIn(finalCenterRange),
        y = (base.y + preset.translateY).coerceIn(finalCenterRange),
        scale = finalScale,
        rotationDeg = base.rotationDeg + preset.rotationDeg,
        opacity = (base.opacity * preset.opacity).coerceIn(0f, 1f)
    )
}

/**
 * Interactive PiP overlay canvas, rendered inside the preview frame.
 *
 * Every overlay clip (video / image on the V2..V10 tracks) that is active
 * at [currentTimeMs] is drawn at its effective transform (keyframe-aware).
 * Tap selects, drag moves, pinch scales + rotates, and the selected
 * overlay shows CapCut-style handles: delete (top-end), resize
 * (bottom-end) and rotate (bottom-start, drag around the box). Video
 * overlays play live through [overlayPlayer] (bound to
 * [overlayPlayerClipId] by the screen); image overlays render via Coil.
 * Taps that miss every overlay are NOT consumed, so the preview's own
 * tap handler (screen controls) keeps working.
 *
 * Media kind comes from [overlayIsVideo] (OverlayMediaProbe) — the clip
 * type is always OVERLAY, so the media itself answers video-vs-image.
 * Missing entry = probe still running → a loading placeholder, never a
 * black box presented as content.
 */
@Composable
fun PipOverlayCanvas(
    overlayClips: List<MediaClip>,
    selectedOverlayClipId: String?,
    currentTimeMs: Long,
    overlayPlayer: ExoPlayer?,
    overlayPlayerClipId: String?,
    onSelectOverlayClip: (String?) -> Unit,
    onMoveOverlayClip: (id: String, dx: Float, dy: Float, persist: Boolean) -> Unit,
    onScaleOverlayClip: (id: String, scale: Float, persist: Boolean) -> Unit,
    onRotateOverlayClip: (id: String, deltaDeg: Float, persist: Boolean) -> Unit,
    // FREE transform (pinch zoom / two-finger rotate / drag) applied as one
    // unified matrix; persists through pipX/pipY/pipScale/pipRotationDeg.
    onFreeTransformOverlayClip: (id: String, free: FreeClipTransform, persist: Boolean) -> Unit,
    onOverlayGestureEnd: (id: String) -> Unit,
    onRemoveOverlayClip: (String) -> Unit,
    onDuplicateOverlayClip: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    overlayIsVideo: Map<String, Boolean> = emptyMap(),
    // Upsert a keyframe at [timeMs] with the given ABSOLUTE overlay
    // transform. Used by gestures when the clip has keyframes (the
    // gesture edits the keyframe, not the pip base values). Null =
    // keyframe editing unsupported (falls back to base setters).
    onUpsertOverlayKeyframe: ((id: String, timeMs: Long, x: Float, y: Float, scale: Float, rotationDeg: Float, opacity: Float, persist: Boolean) -> Unit)? = null
) {
    // Hard frame clip: overlay, selection outline and handles can
    // never draw outside the video frame (Prince screenshot, 21 Dec
    // 2026: rotated overlay covered the header/Export button).
    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        val context = LocalContext.current
        val density = LocalDensity.current
        val canvasWpx = with(density) { maxWidth.toPx() }
        val canvasHpx = with(density) { maxHeight.toPx() }
        if (canvasWpx < 1f || canvasHpx < 1f) return@BoxWithConstraints

        // Deterministic stacking order matching export: ascending trackIndex
        // so higher trackIndex (newer/lower timeline row) draws last (on top).
        val activeClips = overlayClips
            .filter { it.isOverlayActiveAt(currentTimeMs) }
            .sortedBy { it.trackIndex }
        val selectedId = selectedOverlayClipId
        val playerClip = activeClips.firstOrNull { it.id == overlayPlayerClipId }
        LaunchedEffect(
            overlayPlayer, playerClip?.id, playerClip?.videoCrop, playerClip?.workspaceEffects,
            playerClip?.gpuFilterConfig, playerClip?.projectVideoEffectId
        ) {
            // Grade (Prince, 10 Dec 2026): the overlay's LUT filter +
            // combined colour matrix (OverlayGrade — the same values
            // the export's PipOverlayGlEffect consumes), after the
            // geometry/workspace effects, mirroring the main path's
            // order. Before this, the overlay player rendered the raw
            // video no matter what filter/effect was applied to it.
            val gradeEffects = playerClip?.let { clip ->
                buildList<androidx.media3.common.Effect> {
                    com.apexstudio.app.data.filter.OverlayGrade.lutPresetId(clip)?.let { pid ->
                        com.apexstudio.app.data.filter.FilterManifest.presetById(pid)?.let { preset ->
                            add(
                                com.apexstudio.app.data.filter.LutFilterGlEffect(
                                    context, preset,
                                    intensity = com.apexstudio.app.data.filter.OverlayGrade.lutIntensity(clip)
                                )
                            )
                        }
                    }
                    com.apexstudio.app.data.filter.OverlayGrade.combinedMatrix(clip)?.let { matrix ->
                        add(com.apexstudio.app.data.filter.ColorMatrixGlEffect(matrix))
                    }
                }
            } ?: emptyList()
            overlayPlayer?.setVideoEffects(
                listOfNotNull(VideoCropGlEffect.fromSettings(playerClip?.videoCrop)) +
                    WorkspaceEffectGlEffect.forClip(playerClip) +
                    gradeEffects
            )
        }

        // Canvas-level gesture (Prince, 17 Dec 2026): the old item-level
        // detector only received pointers that went DOWN inside the small
        // overlay box, so two-finger pinch/360-rotate died whenever the
        // second finger landed outside the box, and pre-slop rotation was
        // discarded. This detector owns the whole frame, hit-tests the
        // overlay itself, captures a base transform when the second
        // finger lands, and applies total pan/scale/rotation from that
        // base (1:1 finger movement, nothing discarded). Misses are NOT
        // consumed, so preview tap/controls keep working; handle touches
        // on the selected overlay are left to the handle detectors.
        val latestClips by rememberUpdatedState(activeClips)
        val latestSelectedId by rememberUpdatedState(selectedId)
        val latestTimeMs by rememberUpdatedState(currentTimeMs)
        val latestOnSelect by rememberUpdatedState(onSelectOverlayClip)
        val latestOnMove by rememberUpdatedState(onMoveOverlayClip)
        val latestOnScale by rememberUpdatedState(onScaleOverlayClip)
        val latestOnRotate by rememberUpdatedState(onRotateOverlayClip)
        val latestOnGestureEnd by rememberUpdatedState(onOverlayGestureEnd)
        val latestOnUpsertKeyframe by rememberUpdatedState(onUpsertOverlayKeyframe)
        val latestOnFreeTransform by rememberUpdatedState(onFreeTransformOverlayClip)

        fun safeTransform(clip: MediaClip): Triple<EffOverlayTransform, Pair<Float, Float>, Pair<Float, Float>> {
            val e = effectiveOverlayTransform(clip, latestTimeMs)
            val safeScale = overlayZoomScale(e.scale)
            val box = pipBoxSizePx(clip, canvasWpx, safeScale)
            val center = clampOverlayCenter(
                e.x, e.y, canvasWpx, canvasHpx, box.first, box.second, e.rotationDeg
            )
            return Triple(e.copy(x = center.first, y = center.second, scale = safeScale), box, center)
        }

        fun hitTest(pos: Offset): Pair<MediaClip, Offset>? {
            for (clip in latestClips.asReversed()) {
                val (e, box, center) = safeTransform(clip)
                val dx = pos.x - center.first * canvasWpx
                val dy = pos.y - center.second * canvasHpx
                val rad = Math.toRadians(e.rotationDeg.toDouble())
                val cosR = cos(rad).toFloat()
                val sinR = sin(rad).toFloat()
                val lx = dx * cosR + dy * sinR
                val ly = -dx * sinR + dy * cosR
                if (kotlin.math.abs(lx) <= box.first / 2f &&
                    kotlin.math.abs(ly) <= box.second / 2f
                ) {
                    return clip to Offset(lx + box.first / 2f, ly + box.second / 2f)
                }
            }
            return null
        }

        fun applyTransform(
            clipId: String,
            x: Float,
            y: Float,
            scale: Float,
            rotationDeg: Float,
            persist: Boolean
        ) {
            val clip = latestClips.firstOrNull { it.id == clipId } ?: return
            val e = effectiveOverlayTransform(clip, latestTimeMs)
            val safeScale = overlayZoomScale(scale)
            val box = pipBoxSizePx(clip, canvasWpx, safeScale)
            val (safeX, safeY) = clampOverlayCenter(
                x, y, canvasWpx, canvasHpx, box.first, box.second, rotationDeg
            )
            if (clip.keyframes.keyframes.isNotEmpty() && latestOnUpsertKeyframe != null) {
                val t = latestTimeMs
                val nearest = clip.keyframes.keyframes.minByOrNull {
                    kotlin.math.abs(it.timeMs - t)
                }
                val upsertTime = if (nearest != null &&
                    kotlin.math.abs(nearest.timeMs - t) <= 1000L
                ) nearest.timeMs else t
                latestOnUpsertKeyframe?.invoke(
                    clipId, upsertTime, safeX, safeY, safeScale, rotationDeg,
                    e.opacity, persist
                )
            } else {
                if (safeX != e.x || safeY != e.y) {
                    latestOnMove(clipId, safeX - e.x, safeY - e.y, persist)
                }
                if (safeScale != e.scale) latestOnScale(clipId, safeScale, persist)
                var rotDelta = (rotationDeg - e.rotationDeg) % 360f
                if (rotDelta > 180f) rotDelta -= 360f
                if (rotDelta < -180f) rotDelta += 360f
                if (rotDelta != 0f) latestOnRotate(clipId, rotDelta, persist)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .pointerInput(canvasWpx, canvasHpx, density) {
                    awaitEachGesture {
                        // Main pass, not Initial: consuming drag moves
                        // in Initial stopped the second finger's down
                        // from ever reaching this detector, so
                        // drag-then-pinch/rotate was dead (CI test
                        // dragThenSecondFingerRotatesWithoutDivideByZero:
                        // moves fired, scale/rotate never did). Handle
                        // detectors are children, so they still win in
                        // Main pass and are excluded above by hit-test.
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Main
                        )
                        val hit = hitTest(down.position)
                        val selectedClip = latestClips.firstOrNull {
                            it.id == latestSelectedId
                        }
                        // Selected overlay's handles own their touches.
                        if (hit != null && hit.first.id == latestSelectedId) {
                            val (e, box, _) = safeTransform(hit.first)
                            if (pipHandleLocalHitTest(
                                    hit.second, box.first, box.second, density.density
                                )
                            ) return@awaitEachGesture
                        }
                        var targetId = hit?.first?.id
                        var claimed = false
                        // 0 = undecided, 1 = one-finger drag,
                        // 2 = two-finger transform. Re-seed the base
                        // whenever the finger count changes category:
                        // drag-then-second-finger left baseDistance
                        // at 0 (divide by zero, Kilo #517).
                        var gestureMode = 0
                        var base: EffOverlayTransform? = null
                        var baseCentroid = down.position
                        var baseDistance = 0f
                        var baseAngle = 0f
                        var downPos = down.position
                        // FREE TRANSFORM (pinch zoom / two-finger rotate / drag).
                        // The overlay's clip-level free transform (zoom beyond the
                        // old 0.9 export cap, rotation past 180°, pan) is applied
                        // by accumulating ONE matrix from the gesture base, so a
                        // finger add/lift never jumps: the focal point under the
                        // fingers stays fixed and the base is re-seeded from the
                        // CURRENT transform (including the free part) on mode
                        // changes, never from stale pre-free values.
                        var freeBase: FreeClipTransform? = null
                        var freeBaseCentroid = Offset.Zero
                        var freeBaseDistance = 0f
                        var freeBaseAngle = 0f
                        var freeFocalFrame = floatArrayOf(0.5f, 0.5f)
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) {
                                    // Tap on an overlay toggles selection;
                                    // a miss was never consumed, so the
                                    // preview tap handler already ran.
                                    if (!claimed && hit != null && event.changes.none { it.isConsumed }) {
                                        event.changes.forEach { it.consume() }
                                        latestOnSelect(
                                            if (hit.first.id == latestSelectedId) null
                                            else hit.first.id
                                        )
                                    }
                                    break
                                }
                                if (pressed.size >= 2) {
                                    // Two fingers: transform the hit overlay,
                                    // or the selected one when fingers land
                                    // elsewhere in the frame.
                                    if (targetId == null) targetId = selectedClip?.id
                                    val id = targetId ?: continue
                                    val p0 = pressed[0].position
                                    val p1 = pressed[1].position
                                    val centroid = Offset(
                                        (p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f
                                    )
                                    val distance = hypot(p1.x - p0.x, p1.y - p0.y)
                                    val angle = atan2(p1.y - p0.y, p1.x - p0.x) *
                                        (180f / Math.PI.toFloat())
                                    if (gestureMode != 2 && event.changes.any { it.isConsumed }) continue
                                    val clip = latestClips.firstOrNull { it.id == id }
                                        ?: continue
                                    if (gestureMode != 2) {
                                        gestureMode = 2
                                        claimed = true
                                        if (id != latestSelectedId) latestOnSelect(id)
                                        val (effective, _, _) = safeTransform(clip)
                                        base = effective
                                        baseCentroid = centroid
                                        baseDistance = distance.coerceAtLeast(1f)
                                        baseAngle = angle
                                        // Seed the free transform from the clip's
                                        // current value (persisted base + any live
                                        // free transform) at the finger centroid.
                                        freeBase = currentFreeTransform(clip)
                                        freeBaseCentroid = centroid
                                        freeBaseDistance = distance.coerceAtLeast(1f)
                                        freeBaseAngle = angle
                                        freeFocalFrame = framePoint(
                                            centroid, canvasWpx, canvasHpx
                                        )
                                    }
                                    val b = base ?: continue
                                    val fb = freeBase
                                    if (fb != null) {
                                        // Unified: pan (centroid delta) + pinch
                                        // (distance ratio) + rotate (angle delta)
                                        // in ONE matrix anchored at the finger
                                        // focal point. Re-seeding on mode change
                                        // keeps the focal point pinned so a finger
                                        // add/lift never jumps.
                                        val zoomFactor = if (freeBaseDistance > 0f) {
                                            distance / freeBaseDistance
                                        } else 1f
                                        var angleDelta = angle - freeBaseAngle
                                        while (angleDelta <= -180f) angleDelta += 360f
                                        while (angleDelta > 180f) angleDelta -= 360f
                                        val panX = (centroid.x - freeBaseCentroid.x) / canvasWpx
                                        val panY = (centroid.y - freeBaseCentroid.y) / canvasHpx
                                        val updated = fb.applyGesture(
                                            panX = panX,
                                            panY = panY,
                                            zoomFactor = zoomFactor,
                                            deltaRotationDeg = angleDelta,
                                            focalFrame = freeFocalFrame
                                        )
                                        latestOnFreeTransform?.invoke(
                                            id, updated, persist = false
                                        )
                                    } else {
                                        var angleDelta = angle - baseAngle
                                        while (angleDelta <= -180f) angleDelta += 360f
                                        while (angleDelta > 180f) angleDelta -= 360f
                                        applyTransform(
                                            id,
                                            b.x + (centroid.x - baseCentroid.x) / canvasWpx,
                                            b.y + (centroid.y - baseCentroid.y) / canvasHpx,
                                            b.scale * (distance / baseDistance),
                                            b.rotationDeg + angleDelta,
                                            persist = false
                                        )
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (targetId != null) {
                                    val pos = pressed[0].position
                                    if (gestureMode == 2) {
                                        // One finger lifted mid-transform:
                                        // re-seed the free transform from the
                                        // CURRENT value and the remaining finger
                                        // so the overlay does not jump.
                                        gestureMode = 1
                                        val clip = latestClips.firstOrNull {
                                            it.id == targetId
                                        } ?: continue
                                        val (effective, _, _) = safeTransform(clip)
                                        base = effective
                                        baseCentroid = pos
                                        freeBase = currentFreeTransform(clip)
                                        freeBaseCentroid = pos
                                        freeBaseDistance = 0f
                                        freeBaseAngle = 0f
                                        freeFocalFrame = framePoint(
                                            pos, canvasWpx, canvasHpx
                                        )
                                    } else if (!claimed &&
                                        !pressed[0].isConsumed &&
                                        (pos - downPos).getDistance() >
                                        viewConfiguration.touchSlop
                                    ) {
                                        claimed = true
                                        gestureMode = 1
                                        if (targetId != latestSelectedId) {
                                            latestOnSelect(targetId)
                                        }
                                        val clip = latestClips.firstOrNull {
                                            it.id == targetId
                                        } ?: continue
                                        base = safeTransform(clip).first
                                        // Base pan from the DOWN point so the
                                        // pre-slop movement is not lost: the
                                        // overlay follows the finger 1:1.
                                        baseCentroid = downPos
                                    }
                                    if (claimed && base != null) {
                                        val b = base!!
                                        val fb = freeBase
                                        if (fb != null && gestureMode == 2) {
                                            // One finger still down after a
                                            // two-finger transform: continue
                                            // panning in the same matrix, anchored
                                            // at the last focal point, so the
                                            // overlay follows 1:1 without jumping.
                                            val updated = fb.applyGesture(
                                                panX = (pos.x - freeBaseCentroid.x) / canvasWpx,
                                                panY = (pos.y - freeBaseCentroid.y) / canvasHpx,
                                                zoomFactor = 1f,
                                                deltaRotationDeg = 0f,
                                                focalFrame = freeFocalFrame
                                            )
                                            latestOnFreeTransform?.invoke(
                                                targetId!!, updated, persist = false
                                            )
                                        } else {
                                            applyTransform(
                                                targetId!!,
                                                b.x + (pos.x - baseCentroid.x) / canvasWpx,
                                                b.y + (pos.y - baseCentroid.y) / canvasHpx,
                                                b.scale,
                                                b.rotationDeg,
                                                persist = false
                                            )
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        } finally {
                            if (claimed) targetId?.let { latestOnGestureEnd(it) }
                        }
                    }
                }
        ) {
            // CapCut-style snap-to-center alignment guides when the selected
            // overlay's UNIFIED free transform centre is near the frame
            // centre (X position Centre / Y position Centre). The guide is
            // drawn from the same free transform the gesture uses, so it
            // tracks zoom/rotation/pan and snaps out as soon as the user
            // keeps dragging (snap tolerance, escapable).
            val selectedOverlay = activeClips.firstOrNull { it.id == selectedId }
            if (selectedOverlay != null) {
                val effGuide = effectiveOverlayTransform(selectedOverlay, currentTimeMs)
                val snap = evaluateSnaps(FreeClipTransform(centerX = effGuide.x, centerY = effGuide.y))
                if (snap.anySnap) {
                    val snapGuideColor = ApexPalette.NeonCyan.copy(alpha = 0.85f)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                        snap.guideLinesFor(size.width, size.height).forEach { line ->
                            if (line is ClipGuideLine.Vertical) {
                                drawLine(
                                    color = snapGuideColor,
                                    start = Offset(line.xPx, 0f),
                                    end = Offset(line.xPx, size.height),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = dash
                                )
                            } else {
                                drawLine(
                                    color = snapGuideColor,
                                    start = Offset(0f, line.yPx),
                                    end = Offset(size.width, line.yPx),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = dash
                                )
                            }
                        }
                    }
                }
            }
            for (clip in activeClips) {
                key(clip.id) {
                    PipOverlayItem(
                        clip = clip,
                        isSelected = clip.id == selectedId,
                        canvasWpx = canvasWpx,
                        canvasHpx = canvasHpx,
                        currentTimeMs = currentTimeMs,
                        isVideo = overlayIsVideo[clip.id],
                        overlayPlayer = overlayPlayer,
                        overlayPlayerClipId = overlayPlayerClipId,
                        onMoveOverlayClip = onMoveOverlayClip,
                        onScaleOverlayClip = onScaleOverlayClip,
                        onRotateOverlayClip = onRotateOverlayClip,
                        onFreeTransformOverlayClip = onFreeTransformOverlayClip,
                        onSelectOverlayClip = onSelectOverlayClip,
                        onOverlayGestureEnd = onOverlayGestureEnd,
                        onRemoveOverlayClip = onRemoveOverlayClip,
                        onDuplicateOverlayClip = onDuplicateOverlayClip,
                        onUpsertOverlayKeyframe = onUpsertOverlayKeyframe
                    )
                }
            }
        }
    }
}

/** Screen-space point -> normalised frame point (0..1, left/top origin). */
internal fun framePoint(pointer: Offset, canvasWpx: Float, canvasHpx: Float): FloatArray =
    floatArrayOf(
        if (canvasWpx > 0f) pointer.x / canvasWpx else 0.5f,
        if (canvasHpx > 0f) pointer.y / canvasHpx else 0.5f
    )

/**
 * Current unified free transform of an overlay clip, expressed relative to the
 * persisted base (zoom 1 == the clip's pipScale). The gesture seeds from this
 * value, so after the first free gesture the next delta starts from the CURRENT
 * matrix (persisted base * free zoom) instead of the old base — what makes a
 * two-finger gesture continuous across finger add/lift and snap/persist.
 */
internal fun currentFreeTransform(clip: MediaClip): FreeClipTransform {
    if (!clip.isOverlayLayerClip) return FreeClipTransform()
    val baseScale = clip.pipScale.coerceAtLeast(0.0001f)
    return FreeClipTransform(
        centerX = clip.pipX,
        centerY = clip.pipY,
        // Absolute scale expressed relative to the persisted base (1 = base).
        zoom = clip.pipScale / baseScale,
        rotationDeg = clip.pipRotationDeg,
        rawRotationDeg = clip.pipRotationDeg
    )
}

/**
 * Write a free transform onto an overlay clip through the SAME persistence
 * path the VM uses (pipX/pipY/pipScale/pipRotationDeg), so the preview and
 * the export PiP effect agree. Live updates use persist=false equivalent by
 * writing the project clip and letting the screen's VM flush on gesture end.
 */
internal fun applyFreeTransformToOverlayClip(
    clip: MediaClip,
    free: FreeClipTransform
): MediaClip = persistFreeTransformToClip(clip, free, playheadMs = 0L)

/** Handle rectangles match the control layout, expressed in item-local pixels. */
private fun pipHandleLocalHitTest(
    pos: Offset,
    boxW: Float,
    boxH: Float,
    density: Float
): Boolean {
    fun inside(left: Float, top: Float, right: Float, bottom: Float) =
        pos.x in left..right && pos.y in top..bottom

    // Handles sit inside all four corners (36dp targets):
    // top-start delete (X), top-end rotate, bottom-start duplicate,
    // bottom-end resize/expand. The centre stays free for dragging.
    return inside(0f, 0f, 36f * density, 36f * density) ||
            inside(boxW - 36f * density, 0f, boxW, 36f * density) ||
            inside(0f, boxH - 36f * density, 36f * density, boxH) ||
            inside(boxW - 36f * density, boxH - 36f * density, boxW, boxH)
}

private fun OverlayBlend.toComposeBlendMode(): BlendMode = when (this) {
    OverlayBlend.NORMAL -> BlendMode.SrcOver
    OverlayBlend.SCREEN -> BlendMode.Screen
    OverlayBlend.MULTIPLY -> BlendMode.Multiply
    OverlayBlend.OVERLAY -> BlendMode.Overlay
    OverlayBlend.SOFT_LIGHT -> BlendMode.Softlight
    OverlayBlend.DODGE -> BlendMode.ColorDodge
    OverlayBlend.DARKEN -> BlendMode.Darken
    OverlayBlend.LIGHTEN -> BlendMode.Lighten
    OverlayBlend.HARD_LIGHT -> BlendMode.Hardlight
}

/**
 * Preview alphas for splice/blend, matching export semantics
 * (PipOverlayGlEffect: blended = mix(pip, blendFn(video, pip),
 * strength); out = blended * opacity + video * (1 - opacity)).
 * Compose cannot mix in one draw, so preview draws the overlay
 * SrcOver at opacity*(1-strength) first, then blended at
 * opacity*strength. At strength 1 this is a single blended draw
 * (CapCut splice: black background disappears under Screen).
 */
internal fun splicePreviewAlphas(strength: Float, opacity: Float): Pair<Float, Float> {
    val s = strength.coerceIn(0f, 1f)
    val o = opacity.coerceIn(0f, 1f)
    return (o * (1f - s)) to (o * s)
}

private class BlendedFrameHolder {
    var bitmap: Bitmap? = null
}

/**
 * Live VIDEO overlay with splice/blend in preview (Prince,
 * 19 Dec 2026). AndroidView/PlayerView is not drawn through the
 * Compose draw phase, so the saveLayer blend used for image
 * overlays had NO effect on video and the black box stayed —
 * splice looked missing. Here the player keeps playing into its
 * TextureView (invisible, alpha 0, full size so frames render),
 * each frame is captured into a reused bitmap (capped 720px wide)
 * and drawn in a Compose Canvas with the real blend mode against
 * the main video below. Preview then matches export blend maths.
 */
@Composable
private fun BlendedVideoOverlay(
    player: ExoPlayer,
    blend: OverlayBlend,
    strength: Float,
    opacity: Float,
    flipH: Boolean,
    flipV: Boolean,
    modifier: Modifier = Modifier
) {
    val blendRef = rememberUpdatedState(blend.toComposeBlendMode())
    val strengthRef = rememberUpdatedState(strength)
    val opacityRef = rememberUpdatedState(opacity)
    val flipHRef = rememberUpdatedState(flipH)
    val flipVRef = rememberUpdatedState(flipV)
    val holder = remember { BlendedFrameHolder() }
    val playerViewRef = remember { mutableStateOf<PlayerView?>(null) }
    var frame by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        onDispose {
            holder.bitmap?.recycle()
            holder.bitmap = null
        }
    }

    LaunchedEffect(player) {
        while (true) {
            withFrameMillis {
                val tv = playerViewRef.value?.videoSurfaceView
                    as? android.view.TextureView ?: return@withFrameMillis
                if (!tv.isAvailable || tv.width <= 0 || tv.height <= 0) {
                    return@withFrameMillis
                }
                val targetW = minOf(720, tv.width)
                val targetH = maxOf(
                    1, (tv.height.toFloat() * targetW / tv.width).roundToInt()
                )
                val existing = holder.bitmap
                val bitmap = if (existing == null ||
                    existing.width != targetW || existing.height != targetH
                ) {
                    runCatching {
                        Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    }.getOrNull()?.also {
                        holder.bitmap = it
                        existing?.recycle()
                    } ?: return@withFrameMillis
                } else {
                    existing
                }
                val captured = runCatching { tv.getBitmap(bitmap) }.getOrNull()
                if (captured != null) frame++
            }
        }
    }

    Box(modifier = modifier.testTag("pip-overlay-video-blended")) {
        AndroidView(
            factory = { ctx ->
                createOverlayPlayerView(ctx, player).apply {
                    alpha = 0f
                    playerViewRef.value = this
                }
            },
            update = { view ->
                view.player = player
                view.alpha = 0f
                playerViewRef.value = view
            },
            modifier = Modifier.fillMaxSize()
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read frame so every captured frame redraws.
            @Suppress("UNUSED_EXPRESSION") frame
            val bitmap = holder.bitmap ?: return@Canvas
            val (srcOverAlpha, blendAlpha) =
                splicePreviewAlphas(strengthRef.value, opacityRef.value)
            if (srcOverAlpha <= 0f && blendAlpha <= 0f) return@Canvas
            val dstSize = IntSize(
                size.width.roundToInt().coerceAtLeast(1),
                size.height.roundToInt().coerceAtLeast(1)
            )
            val image = bitmap.asImageBitmap()
            withTransform({
                scale(
                    scaleX = if (flipHRef.value) -1f else 1f,
                    scaleY = if (flipVRef.value) -1f else 1f,
                    pivot = center
                )
            }) {
                if (srcOverAlpha > 0f) {
                    drawImage(
                        image = image,
                        dstOffset = IntOffset.Zero,
                        dstSize = dstSize,
                        alpha = srcOverAlpha,
                        blendMode = BlendMode.SrcOver
                    )
                }
                if (blendAlpha > 0f) {
                    drawImage(
                        image = image,
                        dstOffset = IntOffset.Zero,
                        dstSize = dstSize,
                        alpha = blendAlpha,
                        blendMode = blendRef.value
                    )
                }
            }
        }
    }
}

@Composable
private fun PipOverlayItem(
    clip: MediaClip,
    isSelected: Boolean,
    canvasWpx: Float,
    canvasHpx: Float,
    currentTimeMs: Long,
    isVideo: Boolean?,
    overlayPlayer: ExoPlayer?,
    overlayPlayerClipId: String?,
    onMoveOverlayClip: (id: String, dx: Float, dy: Float, persist: Boolean) -> Unit,
    onScaleOverlayClip: (id: String, scale: Float, persist: Boolean) -> Unit,
    onRotateOverlayClip: (id: String, deltaDeg: Float, persist: Boolean) -> Unit,
    onFreeTransformOverlayClip: (id: String, free: FreeClipTransform, persist: Boolean) -> Unit,
    onSelectOverlayClip: (String?) -> Unit,
    onOverlayGestureEnd: (id: String) -> Unit,
    onRemoveOverlayClip: (String) -> Unit,
    onDuplicateOverlayClip: ((String) -> Unit)? = null,
    onUpsertOverlayKeyframe: ((id: String, timeMs: Long, x: Float, y: Float, scale: Float, rotationDeg: Float, opacity: Float, persist: Boolean) -> Unit)?
) {
    val density = LocalDensity.current
    val latest by rememberUpdatedState(clip)
    val latestTimeMs by rememberUpdatedState(currentTimeMs)
    val latestIsSelected by rememberUpdatedState(isSelected)
    val latestOnSelect by rememberUpdatedState(onSelectOverlayClip)
    val latestOnMove by rememberUpdatedState(onMoveOverlayClip)
    val latestOnScale by rememberUpdatedState(onScaleOverlayClip)
    val latestOnRotate by rememberUpdatedState(onRotateOverlayClip)
    val latestOnGestureEnd by rememberUpdatedState(onOverlayGestureEnd)
    val latestOnUpsertKeyframe by rememberUpdatedState(onUpsertOverlayKeyframe)
    val latestOnFreeTransform by rememberUpdatedState(onFreeTransformOverlayClip)
    val eff = effectiveOverlayTransform(clip, currentTimeMs)
    // NOTE: the gesture helpers below run in long-lived pointerInput
    // coroutines — they must NOT capture hasKeyframes from composition
    // (it goes stale when keyframes are added/removed). They read
    // latest.keyframes fresh on every call.

    // Gesture routing: with keyframes, a drag edits the keyframe at the
    // playhead (upsert) instead of the pip base values — otherwise the
    // drag would be invisible while keyframes are active. The upsert
    // snaps to the nearest existing keyframe within 1s so dragging
    // during playback does not spray a keyframe per frame.
    fun upsertTimeMs(): Long {
        val t = latestTimeMs
        val nearest = latest.keyframes.keyframes.minByOrNull {
            kotlin.math.abs(it.timeMs - t)
        }
        return if (nearest != null && kotlin.math.abs(nearest.timeMs - t) <= 1000L) {
            nearest.timeMs
        } else t
    }
    fun moveBy(dx: Float, dy: Float, persist: Boolean) {
        val c = latest
        val e = effectiveOverlayTransform(c, latestTimeMs)
        val box = pipBoxSizePx(c, canvasWpx, e.scale)
        val (safeX, safeY) = clampOverlayCenter(
            e.x + dx, e.y + dy, canvasWpx, canvasHpx, box.first, box.second, e.rotationDeg
        )
        if (latest.keyframes.keyframes.isNotEmpty() && latestOnUpsertKeyframe != null) {
            latestOnUpsertKeyframe?.invoke(
                c.id, upsertTimeMs(),
                safeX, safeY,
                e.scale, e.rotationDeg, e.opacity, persist
            )
        } else {
            latestOnMove(c.id, safeX - e.x, safeY - e.y, persist)
        }
    }
    fun scaleTo(scale: Float, persist: Boolean) {
        val c = latest
        val e = effectiveOverlayTransform(c, latestTimeMs)
        // Zoom in/out inside the frame: up to MAX, overflow clipped.
        val safeScale = overlayZoomScale(scale)
        val box = pipBoxSizePx(c, canvasWpx, safeScale)
        val (safeX, safeY) = clampOverlayCenter(
            e.x, e.y, canvasWpx, canvasHpx, box.first, box.second, e.rotationDeg
        )
        if (latest.keyframes.keyframes.isNotEmpty() && latestOnUpsertKeyframe != null) {
            latestOnUpsertKeyframe?.invoke(
                c.id, upsertTimeMs(),
                safeX, safeY,
                safeScale,
                e.rotationDeg, e.opacity, persist
            )
        } else {
            if (safeX != e.x || safeY != e.y) {
                latestOnMove(c.id, safeX - e.x, safeY - e.y, persist)
            }
            latestOnScale(c.id, safeScale, persist)
        }
    }
    fun rotateBy(deltaDeg: Float, persist: Boolean) {
        val c = latest
        val e = effectiveOverlayTransform(c, latestTimeMs)
        val newRotation = e.rotationDeg + deltaDeg
        // Rotating grows the bounding box: move the centre into the
        // safe range; any corner past the frame is clipped inside it
        // (360 rotate, Prince 17 + 21 Dec 2026). Scale (zoom) is kept.
        val safeScale = overlayZoomScale(e.scale)
        val box = pipBoxSizePx(c, canvasWpx, safeScale)
        val (safeX, safeY) = clampOverlayCenter(
            e.x, e.y, canvasWpx, canvasHpx, box.first, box.second, newRotation
        )
        if (latest.keyframes.keyframes.isNotEmpty() && latestOnUpsertKeyframe != null) {
            latestOnUpsertKeyframe?.invoke(
                c.id, upsertTimeMs(),
                safeX, safeY, safeScale, newRotation, e.opacity, persist
            )
        } else {
            if (safeX != e.x || safeY != e.y) {
                latestOnMove(c.id, safeX - e.x, safeY - e.y, persist)
            }
            if (safeScale != e.scale) latestOnScale(c.id, safeScale, persist)
            latestOnRotate(c.id, deltaDeg, persist)
        }
    }

    val safeScale = overlayZoomScale(eff.scale)
    val box = pipBoxSizePx(clip, canvasWpx, safeScale)
    val (safeX, safeY) = clampOverlayCenter(
        eff.x, eff.y, canvasWpx, canvasHpx, box.first, box.second, eff.rotationDeg
    )
    val cxPx = safeX * canvasWpx
    val cyPx = safeY * canvasHpx
    val borderPx = clip.overlayBorderWidth.coerceIn(0f, 0.05f) * boxWpx
    val shadowAlpha = clip.overlayShadow.coerceIn(0f, 1f) * 0.45f * eff.opacity.coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .size(
                width = with(density) { boxWpx.toDp() },
                height = with(density) { boxHpx.toDp() }
            )
            .offset {
                IntOffset(
                    (cxPx - boxWpx / 2f).roundToInt(),
                    (cyPx - boxHpx / 2f).roundToInt()
                )
            }
                .graphicsLayer {
                rotationZ = eff.rotationDeg
                // Alpha lives on the CONTENT box below, not here: with
                // it on the outer box an opacity-0 overlay hid even its
                // selection outline/handles, so Prince could not find
                // or fix it on screen (17 Dec 2026).
            }
            .testTag("pip-overlay-item-${clip.id}")
            // Handles sit INSIDE the box corners and the canvas clips
            // at the frame edge, so nothing draws outside the frame.
    ) {
        // Soft drop shadow (properties panel): a blurred dark rect
        // behind the box. Drawn with a framework BlurMaskFilter so it
        // works on every API level (Modifier.blur needs API 31+).
        if (shadowAlpha > 0.01f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val paint = android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(
                        (shadowAlpha * 255).roundToInt().coerceIn(0, 255), 0, 0, 0
                    )
                    maskFilter = android.graphics.BlurMaskFilter(
                        (boxWpx * 0.06f).coerceAtLeast(1f),
                        android.graphics.BlurMaskFilter.Blur.NORMAL
                    )
                }
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(
                        boxWpx * 0.04f, boxHpx * 0.05f,
                        boxWpx * 0.98f, boxHpx * 0.99f,
                        paint
                    )
                }
            }
        }
        // Shape mask (Mask tool) on the overlay: feathered clip with
        // per-pixel opacity, WYSIWYG with the export shader
        // (PipOverlayGlEffect composites maskFactor * opacity).
        val overlayMask = clip.mask?.takeIf { it.enabled && it.opacity > 0.001f }
        val isBlended = clip.overlayBlend != OverlayBlend.NORMAL
        val isLiveVideo = isVideo == true && overlayPlayer != null &&
            overlayPlayerClipId == clip.id
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Media opacity (WYSIWYG with export) + the black box
                // behind it fade together; selection chrome outside
                // this box stays opaque. When spliced/blended there
                // is NO alpha layer and NO black box: both isolated
                // the blend from V1 / kept the black dabba visible
                // (Prince, 19 Dec 2026). Opacity rides the blend
                // draw itself (splicePreviewAlphas / saveLayer alpha).
                .then(
                    if (isBlended) Modifier
                    else Modifier.graphicsLayer {
                        alpha = eff.opacity.coerceIn(0f, 1f)
                    }
                )
                .then(
                    if (isBlended) Modifier
                    else Modifier.background(Color.Black)
                )
                .then(
                    when {
                        overlayMask != null -> Modifier.videoMaskFeatheredClip(overlayMask)
                        !isBlended -> Modifier.clip(RoundedCornerShape(8.dp))
                        else -> Modifier
                    }
                )
                // Blend mode (properties panel): image/still content
                // is drawn into an offscreen layer whose Paint carries
                // the blend mode, compositing against V1. Live VIDEO
                // cannot use this (AndroidView is not drawn through
                // the Compose draw phase) — BlendedVideoOverlay draws
                // captured TextureView frames with the blend instead.
                .then(
                    if (isBlended && isLiveVideo) Modifier
                    else Modifier.drawWithContent {
                        drawIntoCanvas { canvas ->
                            val paint = Paint().apply {
                                blendMode = clip.overlayBlend.toComposeBlendMode()
                                alpha = if (isBlended) {
                                    clip.overlayBlendStrength.coerceIn(0f, 1f) *
                                        eff.opacity.coerceIn(0f, 1f)
                                } else {
                                    clip.overlayBlendStrength.coerceIn(0f, 1f)
                                }
                            }
                            canvas.saveLayer(
                                Rect(Offset.Zero, size), paint
                            )
                            drawContent()
                            canvas.restore()
                        }
                    }
                )
                .then(
                    // Mirror the content (properties panel flip).
                    // Blended live video flips inside its Canvas draw;
                    // a graphicsLayer here would isolate its blend.
                    if (isBlended && isLiveVideo) Modifier
                    else Modifier.graphicsLayer {
                        scaleX = if (clip.overlayFlipH) -1f else 1f
                        scaleY = if (clip.overlayFlipV) -1f else 1f
                    }
                )
                // Border (properties panel): drawn inside the box so
                // it never changes the box layout.
                .then(
                    if (borderPx > 0.5f) Modifier.border(
                        width = with(density) { borderPx.toDp() },
                        color = Color(clip.overlayBorderColor)
                    ) else Modifier
                )
        ) {
            when {
                // Live video overlay through the dedicated player.
                isVideo == true && overlayPlayer != null &&
                        overlayPlayerClipId == clip.id &&
                        clip.overlayBlend != OverlayBlend.NORMAL -> {
                    BlendedVideoOverlay(
                        player = overlayPlayer,
                        blend = clip.overlayBlend,
                        strength = clip.overlayBlendStrength,
                        opacity = eff.opacity,
                        flipH = clip.overlayFlipH,
                        flipV = clip.overlayFlipV,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                isVideo == true && overlayPlayer != null &&
                        overlayPlayerClipId == clip.id -> {
                    AndroidView(
                        // A default PlayerView creates a SurfaceView, which
                        // is outside Compose's transformed/clipped layers and
                        // obscures overlay gestures. The shared layout uses a
                        // TextureView, matching the main preview renderer.
                        factory = { ctx -> createOverlayPlayerView(ctx, overlayPlayer) },
                        update = { view -> view.player = overlayPlayer },
                        modifier = Modifier.fillMaxSize().testTag("pip-overlay-video-${clip.id}")
                    )
                }
                isVideo == true -> {
                    // Video overlay not bound to the one live player
                    // (another video overlay holds it): show its real
                    // frame at the playhead, never a black box with a
                    // clapper icon (Prince, 17 Dec 2026 — V5 sat black
                    // in the corner while V3 played underneath).
                    OverlayVideoStillFrame(clip = clip, currentTimeMs = currentTimeMs)
                }
                clip.hasKnownVideoFilename() -> {
                    // A filename is a trusted extension hint even when the
                    // probe has not answered yet (or cannot answer for a
                    // content:// URI). Decode the real frame at the
                    // playhead instead of showing a bare icon/black box.
                    OverlayVideoStillFrame(clip = clip, currentTimeMs = currentTimeMs)
                }
                isVideo == false -> {
                    // Still overlays use the same rotate/flip/crop/adjust/filter
                    // pipeline as IMAGE clips. This keeps the preview and the
                    // exported overlay pixels consistent instead of showing a
                    // raw Coil bitmap while edits are only stored in metadata.
                    PhotoClipPreview(
                        uri = clip.uri,
                        settings = clip.photoEdit,
                        cropActive = false,
                        onCropChange = {},
                        // Still-overlay grade preview: same OverlayGrade
                        // values the export consumes (video overlays get
                        // them via GL above; stills had no preview hook).
                        gradeLutId = com.apexstudio.app.data.filter.OverlayGrade.lutPresetId(clip),
                        gradeLutIntensity = com.apexstudio.app.data.filter.OverlayGrade.lutIntensity(clip),
                        gradeMatrix = com.apexstudio.app.data.filter.OverlayGrade.combinedMatrix(clip),
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            val crop = clip.videoCrop.sanitized()
                            scaleX = 1f / crop.width
                            scaleY = 1f / crop.height
                            translationX = (0.5f - (crop.left + crop.right) * 0.5f) * size.width * scaleX
                            translationY = (0.5f - (crop.top + crop.bottom) * 0.5f) * size.height * scaleY
                        }.testTag("pip-overlay-image-${clip.id}")
                    )
                }
                clip.hasKnownImageFilename() -> {
                    // Image overlay: Coil decodes the still. A failed
                    // load must NEVER render as a silent black box (the
                    // box background is black, so a failed AsyncImage
                    // looked exactly like the #146 black-box bug). Show
                    // a visible "couldn't load" placeholder with the
                    // clip name so the user knows the media — not the
                    // editor — failed, and can re-pick it.
                    var loadError by remember(clip.id, clip.uri) { mutableStateOf(false) }
                    // Retry counter: a transient I/O failure (slow
                    // storage, grant timing) must not latch a
                    // permanent error — tapping the placeholder
                    // retries the load with a fresh Coil request.
                    var loadAttempts by remember(clip.id, clip.uri) { mutableStateOf(0) }
                    if (loadError) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF2A1215))
                                .clickable {
                                    loadError = false
                                    loadAttempts++
                                }
                                .padding(6.dp)
                                .testTag("pip-overlay-image-${clip.id}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.BrokenImage,
                                contentDescription = null,
                                tint = Color(0xFFE57373),
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "Couldn't load media",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = clip.name,
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 8.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Tap to retry",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 8.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        key(loadAttempts) {
                            AsyncImage(
                                model = clip.uri,
                                contentDescription = "Overlay image",
                                // Stretch to the box — matches the export
                                // GL effect EXACTLY: PipOverlayGlEffect's
                                // fragment shader maps the full texture
                                // onto the box (pipUv = local/half * 0.5
                                // + 0.5, full [0,1] range, no
                                // letterboxing), and the box is sized
                                // w x w/overlayAspect in BOTH preview
                                // (pipBoxSizePx) and export
                                // (computeGeometry: pipH = pipW /
                                // aspect). FillBounds == export mapping.
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    val crop = clip.videoCrop.sanitized()
                                    scaleX = 1f / crop.width
                                    scaleY = 1f / crop.height
                                    translationX = (0.5f - (crop.left + crop.right) * 0.5f) * size.width * scaleX
                                    translationY = (0.5f - (crop.top + crop.bottom) * 0.5f) * size.height * scaleY
                                }.testTag("pip-overlay-image-${clip.id}"),
                                onError = {
                                    android.util.Log.w(
                                        "PipOverlayCanvas",
                                        "Overlay image failed to load (attempt $loadAttempts): ${clip.uri}"
                                    )
                                    loadError = true
                                },
                                onSuccess = { loadError = false }
                            )
                        }
                    }
                }
                else -> OverlayPreviewUnavailable(clip)
            }
        } // inner mask-clip box

        if (isSelected) {
            // One light dashed outline marks only the active edit target;
            // unselected media stays unobscured and the user's own border
            // setting remains a separate, export-matched effect.
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("pip-overlay-selection-outline-${clip.id}")
            ) {
                drawRect(
                    color = Color(0xFF00E5FF),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )
                )
            }
            val boxWdp = with(density) { boxWpx.toDp() }
            val boxHdp = with(density) { boxHpx.toDp() }
            val handleVisualSize = if (boxHdp < 52.dp) 20.dp else 22.dp
            // Delete handle (top-start, inside corner): 36dp target matching hit-test.
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(36.dp)
                    .testTag("pip-overlay-remove-${clip.id}")
                    .clickable { onRemoveOverlayClip(clip.id) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(handleVisualSize)
                        .clip(CircleShape)
                        .background(Color(0xFFE53935))
                        .border(1.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Remove overlay",
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            // Rotate handle (top-end, inside corner): drag around box centre.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(36.dp)
                    .testTag("pip-overlay-rotate-${clip.id}")
                    .pointerInput(clip.id, canvasWpx, canvasHpx, density) {
                        var prevAngle: Float? = null
                        fun centrePx(): Pair<Float, Float> {
                            val effScale = overlayZoomScale(
                                effectiveOverlayTransform(latest, latestTimeMs).scale
                            )
                            val box = pipBoxSizePx(latest, canvasWpx, effScale)
                            // Handle sits at the top-end corner, so box centre
                            // is (36dp - w/2) right of handle origin and h/2 below it.
                            return (with(density) { 36.dp.toPx() } - box.first / 2f) to (box.second / 2f)
                        }
                        detectDragGestures(
                            onDragStart = { down ->
                                val (cx, cy) = centrePx()
                                prevAngle = atan2(
                                    down.y - cy, down.x - cx
                                ) * (180f / Math.PI.toFloat())
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val (cx, cy) = centrePx()
                                val angle = atan2(
                                    change.position.y - cy,
                                    change.position.x - cx
                                ) * (180f / Math.PI.toFloat())
                                val prev = prevAngle
                                prevAngle = angle
                                if (prev != null) {
                                    var delta = angle - prev
                                    while (delta <= -180f) delta += 360f
                                    while (delta > 180f) delta -= 360f
                                    if (delta != 0f) rotateBy(delta, false)
                                }
                            },
                            onDragEnd = { latestOnGestureEnd(latest.id) },
                            onDragCancel = { latestOnGestureEnd(latest.id) }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(handleVisualSize)
                        .clip(CircleShape)
                        .background(Color(0xFF0B1420))
                        .border(1.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.RotateRight,
                        contentDescription = "Rotate overlay",
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            // Duplicate handle (bottom-start, inside corner): clones onto a new layer.
            if (onDuplicateOverlayClip != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .size(36.dp)
                        .testTag("pip-overlay-duplicate-${clip.id}")
                        .clickable { onDuplicateOverlayClip(clip.id) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(handleVisualSize)
                            .clip(CircleShape)
                            .background(Color(0xFF0B1420))
                            .border(1.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "Duplicate overlay",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
            // Resize handle (bottom-end, inside corner): drag to zoom.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(36.dp)
                    .testTag("pip-overlay-resize-${clip.id}")
                    .pointerInput(clip.id, canvasWpx, canvasHpx, density) {
                        var startScale = 1f
                        var acc = 0f
                        var baseSide = 1f
                        detectDragGestures(
                            onDragStart = {
                                startScale = effectiveOverlayTransform(
                                    latest, latestTimeMs
                                ).scale
                                acc = 0f
                                baseSide = (canvasWpx * startScale).coerceAtLeast(1f)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                acc += (dragAmount.x + dragAmount.y)
                                val factor = 1f + acc / baseSide
                                scaleTo(
                                    (startScale * factor).coerceIn(
                                        MediaClipPipScale.MIN,
                                        MediaClipPipScale.MAX
                                    ),
                                    false
                                )
                            },
                            onDragEnd = { latestOnGestureEnd(latest.id) },
                            onDragCancel = { latestOnGestureEnd(latest.id) }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(handleVisualSize)
                        .clip(CircleShape)
                        .background(ApexPalette.NeonCyan)
                        .border(1.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.OpenInFull,
                        contentDescription = "Resize overlay",
                        tint = Color(0xFF061018),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

/**
 * Visible fallback when the media kind is genuinely unanswerable and the
 * filename carries no known extension. Never a bare icon on a black box:
 * name the clip so the failure is identifiable and recoverable through the
 * overlay properties/re-pick flow (Prince, 24 Dec 2026: black PiP with only
 * a tiny icon).
 */
@Composable
private fun OverlayPreviewUnavailable(clip: MediaClip) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF2A1215))
            .padding(8.dp)
            .testTag("pip-overlay-unavailable-${clip.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Default.BrokenImage,
            contentDescription = null,
            tint = Color(0xFFE57373),
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = "Preview unavailable",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = clip.name,
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Still frame for a video overlay that does not hold the single live
 * overlay player. Decoded off the main thread at the playhead's
 * source position, re-decoded when the playhead crosses a 1-second
 * bucket (scrub/play), bounded to 640px. While decoding (or if the
 * frame cannot be read) a dark placeholder with a small clapper
 * shows — never a pure-black box presented as content.
 */
@Composable
private fun OverlayVideoStillFrame(clip: MediaClip, currentTimeMs: Long) {
    val context = LocalContext.current
    val bucketMs = currentTimeMs / 1_000L
    val frame by produceState<Bitmap?>(
        initialValue = null,
        clip.id, clip.uri, clip.trimStartMs, clip.timelineOffsetMs, bucketMs
    ) {
        val relOutputMs = (bucketMs * 1_000L - clip.timelineOffsetMs).coerceAtLeast(0L)
        val sourceMs = clip.trimStartMs.coerceAtLeast(0L) +
            clip.overlaySourceOffsetMs(relOutputMs)
        val decoded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(clip.uri))
                com.apexstudio.app.ai.OfflineVideoFrameDecoder
                    .decode(retriever, sourceMs.coerceAtLeast(0L) * 1_000L, 640)?.bitmap
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
        // No explicit recycle: the previous bitmap may still be on
        // screen until this value lands, and recycling a bitmap being
        // drawn crashes. Frames are bounded (640px, 1/second bucket),
        // so GC reclaims them safely.
        value = decoded
    }
    val bitmap = frame
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("pip-overlay-video-still-${clip.id}")
    ) {
        if (bitmap != null && !bitmap.isRecycled) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Video overlay",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFF10131A)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Movie,
                    contentDescription = "Video overlay",
                    tint = Color(0xFF00F0FF).copy(alpha = 0.7f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}
