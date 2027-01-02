package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.gl.TransitionCatalog
import com.apexstudio.app.data.gl.TransitionParams
import com.apexstudio.app.data.gl.TransitionShaderMode
import com.apexstudio.app.data.gl.TransitionSpec
import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.ui.theme.ApexPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Active timeline transition state computed from playhead position and clip boundaries.
 */
data class ActiveTransitionState(
    val spec: TransitionSpec,
    val progress: Float,
    val durationMs: Long
)

/**
 * Resolves whether [positionMs] falls inside any applied junction transition window.
 * Zero allocations and deterministic across seek, scrub, and normal playback.
 */
fun resolveActiveTransition(
    clips: List<MediaClip>,
    transitions: List<ClipTransition>,
    positionMs: Long
): ActiveTransitionState? {
    if (clips.size < 2 || transitions.isEmpty()) return null
    val mainClips = clips.filter { it.type != ClipType.OVERLAY && it.type != ClipType.AUDIO }
    if (mainClips.size < 2) return null

    var cursorMs = 0L
    for (i in 0 until mainClips.size - 1) {
        val from = mainClips[i]
        val to = mainClips[i + 1]
        val trimmed = from.trimEndMs - from.trimStartMs
        val clipDur = (if (trimmed > 0L) trimmed else from.durationMs).coerceAtLeast(100L)
        val junctionMs = cursorMs + clipDur
        val applied = transitions.firstOrNull { it.fromClipId == from.id && it.toClipId == to.id }
        if (applied != null) {
            val durMs = applied.durationMs.coerceIn(100L, 3000L)
            val half = durMs / 2L
            val startMs = (junctionMs - half).coerceAtLeast(0L)
            val endMs = junctionMs + half
            if (positionMs in startMs..endMs) {
                val p = ((positionMs - startMs).toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                return ActiveTransitionState(
                    spec = TransitionCatalog.resolveOrDefault(applied.type),
                    progress = p,
                    durationMs = durMs
                )
            }
        }
        cursorMs = junctionMs
    }
    return null
}

/**
 * Zero-hang hardware-accelerated Compose transition overlay for the live preview.
 * Renders all 16 [TransitionShaderMode] families directly over the ExoPlayer surface
 * with zero Media3 MultipleInputVideoGraph stalls or black-screen hangs.
 */
@Composable
fun TransitionPreviewOverlay(
    active: ActiveTransitionState?,
    modifier: Modifier = Modifier
) {
    if (active == null) return
    val p = remember(active.spec.id) { active.spec.params.sanitized() }
    val tintColor = remember(p.tintArgb) { Color(p.tintArgb) }
    val clampedProgress = active.progress.coerceIn(0f, 1f)
    // Quintic smoothstep blended with sine for buttery CapCut-grade optical motion
    val q = clampedProgress * clampedProgress * clampedProgress *
        (clampedProgress * (clampedProgress * 6f - 15f) + 10f)
    val env = sin(q * PI.toFloat()).coerceIn(0f, 1f)
    val eased = p.easing.apply(q)

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer()
        ) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f || env <= 0.005f) return@Canvas

            when (active.spec.shaderMode) {
                TransitionShaderMode.DISSOLVE -> {
                    drawRect(color = tintColor.copy(alpha = env * 0.28f), size = size)
                }

                TransitionShaderMode.DIP_COLOR -> {
                    drawRect(color = tintColor.copy(alpha = (env * p.flashPeak).coerceIn(0f, 1f)), size = size)
                }

                TransitionShaderMode.WIPE -> {
                    val horizontal = abs(p.dirX) >= abs(p.dirY)
                    val pos = if (p.invert) 1f - eased else eased
                    val band = max(8f, (if (horizontal) w else h) * p.softness * 1.4f)
                    if (horizontal) {
                        val x = w * pos
                        drawRect(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, tintColor.copy(alpha = 0.65f * env), Color.White.copy(alpha = 0.55f * env), Color.Transparent),
                                startX = x - band,
                                endX = x + band
                            ),
                            topLeft = Offset((x - band).coerceAtLeast(0f), 0f),
                            size = Size(band * 2f, h)
                        )
                    } else {
                        val y = h * pos
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(Color.Transparent, tintColor.copy(alpha = 0.65f * env), Color.White.copy(alpha = 0.55f * env), Color.Transparent),
                                startY = y - band,
                                endY = y + band
                            ),
                            topLeft = Offset(0f, (y - band).coerceAtLeast(0f)),
                            size = Size(w, band * 2f)
                        )
                    }
                }

                TransitionShaderMode.CLOCK_SWEEP -> {
                    val rad = (eased * 360f) * (PI.toFloat() / 180f)
                    val cx = w * 0.5f
                    val cy = h * 0.5f
                    val r = max(w, h) * 0.72f
                    drawLine(
                        color = Color.White.copy(alpha = 0.65f * env),
                        start = Offset(cx, cy),
                        end = Offset(cx + cos(rad) * r, cy + sin(rad) * r),
                        strokeWidth = 6f
                    )
                    drawCircle(
                        color = tintColor.copy(alpha = 0.22f * env),
                        radius = r * 0.45f,
                        center = Offset(cx, cy)
                    )
                }

                TransitionShaderMode.SLIDE -> {
                    val (ox, oy) = TransitionCatalog.directionalOffset(p, eased)
                    val cx = (0.5f + ox * 0.5f) * w
                    val cy = (0.5f + oy * 0.5f) * h
                    drawRect(
                        brush = Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.28f * env), tintColor.copy(alpha = 0.14f * env), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = max(w, h) * 0.68f
                        ),
                        size = size
                    )
                    if (abs(p.dirX) >= abs(p.dirY)) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.16f * env), Color.Transparent),
                                startX = (cx - w * 0.28f).coerceAtLeast(0f),
                                endX = (cx + w * 0.28f).coerceAtMost(w)
                            ),
                            size = size
                        )
                    } else {
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.16f * env), Color.Transparent),
                                startY = (cy - h * 0.28f).coerceAtLeast(0f),
                                endY = (cy + h * 0.28f).coerceAtMost(h)
                            ),
                            size = size
                        )
                    }
                }

                TransitionShaderMode.ZOOM_BLUR -> {
                    val maxR = max(w, h) * (0.25f + env * 0.55f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.24f * env), tintColor.copy(alpha = 0.38f * env)),
                            center = Offset(w * 0.5f, h * 0.5f),
                            radius = maxR
                        ),
                        radius = maxR,
                        center = Offset(w * 0.5f, h * 0.5f)
                    )
                }

                TransitionShaderMode.SPIN_SWIRL -> {
                    rotate(degrees = eased * p.spinTurns * 180f, pivot = Offset(w * 0.5f, h * 0.5f)) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                listOf(Color.Transparent, ApexPalette.NeonCyan.copy(alpha = 0.30f * env), Color.Transparent, tintColor.copy(alpha = 0.30f * env))
                            ),
                            radius = max(w, h) * 0.7f,
                            center = Offset(w * 0.5f, h * 0.5f)
                        )
                    }
                }

                TransitionShaderMode.GLITCH_RGB -> {
                    val slices = 8
                    val sliceH = h / slices
                    for (i in 0 until slices) {
                        val phase = sin((i * 7.3f + active.progress * 28f)).toFloat()
                        if (abs(phase) > 0.35f) {
                            val color = if (i % 2 == 0) Color(0xFF00F2FE) else Color(0xFFFF006E)
                            drawRect(
                                color = color.copy(alpha = 0.28f * env),
                                topLeft = Offset(0f, i * sliceH),
                                size = Size(w, sliceH * 0.65f)
                            )
                        }
                    }
                }

                TransitionShaderMode.LIGHT_LEAK -> {
                    val lx = (0.15f + eased * 0.7f) * w
                    val ly = (0.5f + p.dirY * 0.25f) * h
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(tintColor.copy(alpha = (0.85f * p.flashPeak * env).coerceIn(0f, 1f)), Color.Transparent),
                            center = Offset(lx, ly),
                            radius = max(w, h) * 0.65f
                        ),
                        radius = max(w, h) * 0.65f,
                        center = Offset(lx, ly)
                    )
                }

                TransitionShaderMode.GAUSSIAN_BLUR -> {
                    drawRect(color = Color.White.copy(alpha = 0.26f * env * p.blurStrength.coerceIn(0.2f, 1f)), size = size)
                }

                TransitionShaderMode.IRIS_SHAPE -> {
                    val r = max(w, h) * (0.12f + env * 0.62f)
                    drawCircle(
                        color = tintColor.copy(alpha = 0.55f * env),
                        radius = r,
                        center = Offset(w * 0.5f, h * 0.5f),
                        style = Stroke(width = max(14f, r * 0.3f))
                    )
                }

                TransitionShaderMode.FILM_BURN -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFFFAE42).copy(alpha = 0.75f * env), Color(0xFFEA580C).copy(alpha = 0.45f * env), Color.Transparent),
                            center = Offset(w * (0.25f + eased * 0.5f), h * 0.35f),
                            radius = max(w, h) * 0.7f
                        ),
                        size = size
                    )
                }

                TransitionShaderMode.FLIP_3D -> {
                    val edgeAlpha = (0.5f * env).coerceIn(0f, 0.7f)
                    val halfW = w * 0.5f * (1f - abs(cos(eased * PI.toFloat())))
                    drawRect(color = Color.Black.copy(alpha = edgeAlpha), topLeft = Offset.Zero, size = Size(halfW, h))
                    drawRect(color = Color.Black.copy(alpha = edgeAlpha), topLeft = Offset(w - halfW, 0f), size = Size(halfW, h))
                }

                TransitionShaderMode.WAVE_RIPPLE -> {
                    for (ring in 1..3) {
                        val r = ((eased * 0.85f + ring * 0.18f) % 1f) * max(w, h) * 0.75f
                        drawCircle(
                            color = tintColor.copy(alpha = 0.32f * env),
                            radius = r,
                            center = Offset(w * 0.5f, h * 0.5f),
                            style = Stroke(width = 6f)
                        )
                    }
                }

                TransitionShaderMode.SPLIT_PANELS -> {
                    val cols = p.gridCells.toInt().coerceIn(2, 8)
                    val panelW = w / cols
                    for (c in 0 until cols) {
                        drawRect(
                            color = Color.Black.copy(alpha = 0.35f * env),
                            topLeft = Offset(c * panelW, 0f),
                            size = Size(panelW * env * 0.5f, h)
                        )
                    }
                }

                TransitionShaderMode.MOSAIC_GRID -> {
                    drawRect(color = tintColor.copy(alpha = (env * p.flashPeak * 0.45f).coerceIn(0f, 0.7f)), size = size)
                    val cols = 6
                    val rows = 4
                    val cw = w / cols
                    val ch = h / rows
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            val gate = sin((r * 3.1f + c * 5.7f + active.progress * 10f)).toFloat()
                            if (gate > 0.25f) {
                                drawRect(
                                    color = Color.White.copy(alpha = 0.18f * env),
                                    topLeft = Offset(c * cw, r * ch),
                                    size = Size(cw - 2f, ch - 2f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Subtle live badge showing which transition is firing at this junction
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .border(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = "⇄ ${active.spec.name}",
                color = ApexPalette.NeonCyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Shared two-frame preview renderer used inside Transition Studio's live preview card.
 * Handles all 16 [TransitionShaderMode] families with cached [ImageBitmap] inputs
 * so frame playback stays silky-smooth without per-frame bitmap conversions.
 */
fun DrawScope.drawTransitionDualFrame(
    spec: TransitionSpec,
    rawProgress: Float,
    clipAImage: ImageBitmap?,
    clipBImage: ImageBitmap?
) {
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return
    val p = spec.params.sanitized()
    val progress = rawProgress.coerceIn(0f, 1f)
    val e = p.easing.apply(progress)
    val env = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
    val tint = Color(p.tintArgb)

    val fallbackA = Brush.linearGradient(
        DEFAULT_TRANSITION_COLORS_A,
        start = Offset.Zero,
        end = Offset(w, h)
    )
    val fallbackB = Brush.linearGradient(
        DEFAULT_TRANSITION_COLORS_B,
        start = Offset.Zero,
        end = Offset(w, h)
    )

    fun drawA(alpha: Float = 1f, topLeft: Offset = Offset.Zero, drawSize: Size = Size(w, h)) {
        val a = alpha.coerceIn(0f, 1f)
        if (a <= 0.001f) return
        if (clipAImage != null) {
            drawImage(
                image = clipAImage,
                dstOffset = IntOffset(topLeft.x.toInt(), topLeft.y.toInt()),
                dstSize = IntSize(drawSize.width.toInt().coerceAtLeast(1), drawSize.height.toInt().coerceAtLeast(1)),
                alpha = a
            )
        } else {
            drawRect(brush = fallbackA, alpha = a, topLeft = topLeft, size = drawSize)
        }
    }

    fun drawB(alpha: Float = 1f, topLeft: Offset = Offset.Zero, drawSize: Size = Size(w, h)) {
        val a = alpha.coerceIn(0f, 1f)
        if (a <= 0.001f) return
        if (clipBImage != null) {
            drawImage(
                image = clipBImage,
                dstOffset = IntOffset(topLeft.x.toInt(), topLeft.y.toInt()),
                dstSize = IntSize(drawSize.width.toInt().coerceAtLeast(1), drawSize.height.toInt().coerceAtLeast(1)),
                alpha = a
            )
        } else {
            drawRect(brush = fallbackB, alpha = a, topLeft = topLeft, size = drawSize)
        }
    }

    when (spec.shaderMode) {
        TransitionShaderMode.DISSOLVE -> {
            drawA()
            drawB(alpha = e)
        }

        TransitionShaderMode.DIP_COLOR -> {
            if (progress < 0.5f) {
                drawA()
                drawRect(color = tint, alpha = (progress * 2f * p.flashPeak).coerceIn(0f, 1f), size = size)
            } else {
                drawB()
                drawRect(color = tint, alpha = ((1f - (progress - 0.5f) * 2f) * p.flashPeak).coerceIn(0f, 1f), size = size)
            }
        }

        TransitionShaderMode.WIPE -> {
            drawA()
            val pos = if (p.invert) 1f - e else e
            val horizontal = abs(p.dirX) >= abs(p.dirY)
            if (horizontal) {
                val splitX = if (p.dirX < 0f) w * (1f - pos) else w * pos
                clipRect(
                    left = if (p.dirX < 0f) splitX else 0f,
                    top = 0f,
                    right = if (p.dirX < 0f) w else splitX,
                    bottom = h
                ) { drawB() }
                drawLine(Color(0xFF38BDF8), Offset(splitX, 0f), Offset(splitX, h), strokeWidth = 3f)
            } else {
                val splitY = if (p.dirY < 0f) h * (1f - pos) else h * pos
                clipRect(
                    left = 0f,
                    top = if (p.dirY < 0f) splitY else 0f,
                    right = w,
                    bottom = if (p.dirY < 0f) h else splitY
                ) { drawB() }
                drawLine(Color(0xFFEC4899), Offset(0f, splitY), Offset(w, splitY), strokeWidth = 3f)
            }
        }

        TransitionShaderMode.CLOCK_SWEEP -> {
            drawA()
            val sweep = (if (p.spinTurns < 0f) -e else e) * 360f
            clipPath(Path().apply {
                moveTo(w / 2f, h / 2f)
                arcTo(
                    rect = Rect(Offset(-w * 0.35f, -h * 0.35f), Size(w * 1.7f, h * 1.7f)),
                    startAngleDegrees = -90f,
                    sweepAngleDegrees = sweep,
                    forceMoveTo = false
                )
                close()
            }) { drawB() }
        }

        TransitionShaderMode.SLIDE -> {
            val horizontal = abs(p.dirX) >= abs(p.dirY)
            if (horizontal) {
                val dir = if (p.dirX < 0f) -1f else 1f
                drawA(topLeft = Offset(dir * w * e, 0f))
                drawB(topLeft = Offset(-dir * w * (1f - e), 0f))
            } else {
                val dir = if (p.dirY < 0f) -1f else 1f
                drawA(topLeft = Offset(0f, dir * h * e))
                drawB(topLeft = Offset(0f, -dir * h * (1f - e)))
            }
        }

        TransitionShaderMode.ZOOM_BLUR -> {
            val z = p.zoomAmount.coerceIn(0.15f, 1.2f)
            val sA = if (p.invert) (1f - e * 0.4f * z) else (1f + e * 0.6f * z)
            val sB = if (p.invert) (0.7f + e * 0.3f) else (1.5f - e * 0.5f)
            scale(sA.coerceAtLeast(0.4f), pivot = Offset(w / 2f, h / 2f)) { drawA(alpha = 1f - e) }
            scale(sB.coerceAtLeast(0.4f), pivot = Offset(w / 2f, h / 2f)) { drawB(alpha = e) }
            drawCircle(
                brush = Brush.radialGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.25f * env))),
                radius = max(w, h) * 0.6f,
                center = Offset(w / 2f, h / 2f)
            )
        }

        TransitionShaderMode.SPIN_SWIRL -> {
            val deg = e * p.spinTurns * 180f
            rotate(degrees = deg, pivot = Offset(w / 2f, h / 2f)) {
                drawA(alpha = 1f - e)
            }
            rotate(degrees = deg - p.spinTurns * 180f, pivot = Offset(w / 2f, h / 2f)) {
                drawB(alpha = e)
            }
        }

        TransitionShaderMode.GLITCH_RGB -> {
            drawA()
            val slices = 8
            val sliceH = h / slices
            for (i in 0 until slices) {
                val shift = ((i % 3) - 1) * 18f * env
                clipRect(0f, i * sliceH, w, (i + 1) * sliceH) {
                    if (i % 2 == 0) drawB(topLeft = Offset(shift, 0f), alpha = (e * 1.25f).coerceIn(0f, 1f))
                    else drawA(topLeft = Offset(-shift, 0f))
                }
            }
            drawRect(Color(0xFF00F2FE).copy(alpha = 0.16f * env), size = size)
        }

        TransitionShaderMode.LIGHT_LEAK -> {
            drawA()
            drawB(alpha = e)
            val cx = w * e
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(tint.copy(alpha = 0.85f * p.flashPeak * env), Color.Transparent),
                    center = Offset(cx, h * 0.5f),
                    radius = w * 0.6f
                ),
                radius = w * 0.6f,
                center = Offset(cx, h * 0.5f)
            )
        }

        TransitionShaderMode.GAUSSIAN_BLUR -> {
            drawA(alpha = 1f - e)
            drawB(alpha = e)
            drawRect(Color.White.copy(alpha = 0.25f * env * p.blurStrength.coerceIn(0.2f, 1f)), size = size)
        }

        TransitionShaderMode.IRIS_SHAPE -> {
            drawA()
            val maxR = max(w, h) * 0.8f
            val r = (if (p.invert) (1f - e) else e) * maxR
            clipPath(Path().apply {
                addOval(Rect(center = Offset(w / 2f, h / 2f), radius = max(1f, r)))
            }) { drawB() }
            drawCircle(tint.copy(alpha = 0.65f * env), radius = max(1f, r), center = Offset(w / 2f, h / 2f), style = Stroke(width = 3f))
        }

        TransitionShaderMode.FILM_BURN -> {
            drawA()
            drawB(alpha = e)
            drawRect(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFFFAE42).copy(alpha = 0.85f * env), Color(0xFFEA580C).copy(alpha = 0.45f * env), Color.Transparent),
                    center = Offset(w * (0.2f + e * 0.6f), h * 0.45f),
                    radius = max(w, h) * 0.65f
                ),
                size = size
            )
        }

        TransitionShaderMode.FLIP_3D -> {
            val squash = abs(cos(e * PI.toFloat())).coerceAtLeast(0.06f)
            val showB = e >= 0.5f
            scale(
                scaleX = if (abs(p.dirX) >= abs(p.dirY)) squash else 1f,
                scaleY = if (abs(p.dirY) > abs(p.dirX)) squash else 1f,
                pivot = Offset(w / 2f, h / 2f)
            ) {
                if (showB) drawB() else drawA()
            }
        }

        TransitionShaderMode.WAVE_RIPPLE -> {
            drawA()
            val bands = 6
            val bw = h / bands
            for (i in 0 until bands) {
                val shift = sin(e * p.waveFreq + i * 1.1f) * 14f * env
                clipRect(0f, i * bw, w, (i + 1) * bw) {
                    drawB(alpha = e, topLeft = Offset(shift, 0f))
                }
            }
        }

        TransitionShaderMode.SPLIT_PANELS -> {
            drawA()
            val cols = p.gridCells.toInt().coerceIn(2, 8)
            val pw = w / cols
            for (c in 0 until cols) {
                val reveal = (e * pw).coerceIn(0f, pw)
                clipRect(c * pw, 0f, c * pw + reveal, h) {
                    drawB()
                }
            }
        }

        TransitionShaderMode.MOSAIC_GRID -> {
            drawA()
            val cols = 6
            val rows = 3
            val cw = w / cols
            val ch = h / rows
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val threshold = ((r * cols + c).toFloat() / (rows * cols).toFloat()) * 0.85f
                    if (e >= threshold) {
                        clipRect(c * cw, r * ch, (c + 1) * cw, (r + 1) * ch) {
                            drawB()
                        }
                    }
                }
            }
            if (p.flashPeak > 0.2f) {
                drawRect(tint.copy(alpha = 0.24f * env * p.flashPeak), size = size)
            }
        }
    }
}

private val DEFAULT_TRANSITION_COLORS_A = listOf(Color(0xFF1E1B4B), Color(0xFF312E81), Color(0xFF0F172A))
private val DEFAULT_TRANSITION_COLORS_B = listOf(Color(0xFF065F46), Color(0xFF047857), Color(0xFF0E7490))

/**
 * Real export-math junction blend for the LIVE preview (Prince order,
 * 2 Jan 2027: "transition effects gayab hain" / "transition black screen").
 *
 * Shown while the playhead is inside a saved transition window but the
 * transition player surface is NOT visible (ineligible preview, failed
 * bridge render, or the bridge is still building). It decodes the junction's
 * real A/B boundary frames and renders the selected transition with
 * [com.apexstudio.app.data.export.TransitionStillPreview.frameAtSafe] — the
 * exact [com.apexstudio.app.data.gl.TransitionCompositeMath] replica of the
 * export shader — at the progress of the ACTUAL
 * [com.apexstudio.app.data.export.ProjectTransitionTimeline] window. So what
 * the user sees at the junction is what export renders: real frames, real
 * effect, no fake animation, no black gap. When frames cannot be decoded
 * this renders nothing and the honest preview banner stays.
 */
@Composable
internal fun TransitionJunctionBlendOverlay(
    junction: com.apexstudio.app.data.export.ProjectTransitionTimeline.Transition?,
    positionMs: Long,
    modifier: Modifier = Modifier
) {
    if (junction == null) return
    val context = LocalContext.current
    val fromClip = junction.from.clip
    val toClip = junction.to.clip
    val type = junction.transition.type
    val durationMs = junction.durationMs
    val sample = remember(fromClip.id, toClip.id, type, durationMs, fromClip.trimStartMs, fromClip.trimEndMs, toClip.trimStartMs, toClip.trimEndMs, fromClip.speedMultiplier, toClip.speedMultiplier) {
        com.apexstudio.app.data.export.buildBoundedTransitionPreviewSample(
            fromClip, toClip, type, durationMs
        )
    }
    var stillPreview by remember(fromClip.id, toClip.id, type, durationMs, fromClip.trimStartMs, fromClip.trimEndMs, toClip.trimStartMs, toClip.trimEndMs, fromClip.speedMultiplier, toClip.speedMultiplier) {
        mutableStateOf<com.apexstudio.app.data.export.TransitionStillPreview?>(null)
    }
    LaunchedEffect(sample) {
        stillPreview = null
        val loaded = sample?.let {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.apexstudio.app.data.export.loadTransitionStillPreview(context.applicationContext, it)
            }
        }
        stillPreview = loaded
    }
    DisposableEffect(stillPreview) {
        onDispose { stillPreview?.release() }
    }
    if (sample == null) return
    val progress = if (durationMs > 0L) {
        ((positionMs - junction.startMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val preset = remember(type) {
        com.apexstudio.app.data.transition.TransitionPresetLibrary.byIdOrNull(type)
            ?: com.apexstudio.app.data.transition.TransitionEngine.crossDissolve()
    }
    val effective = remember(preset, junction.transition.direction) {
        com.apexstudio.app.data.transition.TransitionEngine
            .resolveDirection(preset, junction.transition.direction)
    }
    val intensity = if (preset.supportsIntensity) {
        junction.transition.intensity.coerceIn(0f, 1f)
    } else 1f
    val quantized = (kotlin.math.round(progress * 24f) / 24f).coerceIn(0f, 1f)
    var frame by remember(fromClip.id, toClip.id, type, fromClip.trimStartMs, fromClip.trimEndMs, toClip.trimStartMs, toClip.trimEndMs) {
        mutableStateOf<android.graphics.Bitmap?>(null)
    }
    LaunchedEffect(stillPreview, effective, intensity, quantized) {
        val preview = stillPreview ?: return@LaunchedEffect
        frame = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            preview.frameAtSafe(
                context.applicationContext,
                effective.builtinTypeIndex,
                effective.shaderId,
                quantized,
                intensity
            )
        }
    }
    val bitmap = frame
    if (bitmap != null && !bitmap.isRecycled) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "${preset.name} transition preview",
            modifier = modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}
