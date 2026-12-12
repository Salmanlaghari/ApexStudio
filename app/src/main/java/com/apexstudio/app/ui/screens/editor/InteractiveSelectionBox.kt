package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal enum class SelectionHitMode { NONE, MOVE, SCALE, ROTATE }

internal fun normalizeSelectionDeg(deg: Float): Float {
    if (!deg.isFinite()) return 0f
    var r = (deg % 360f + 540f) % 360f - 180f
    if (r == -180f) r = -180f
    return r
}

internal fun rotateSelectionPoint(point: Offset, center: Offset, deg: Float): Offset {
    val rad = (deg.toDouble() * PI / 180.0).toFloat()
    val c = cos(rad.toDouble()).toFloat()
    val s = sin(rad.toDouble()).toFloat()
    val dx = point.x - center.x
    val dy = point.y - center.y
    return Offset(center.x + dx * c - dy * s, center.y + dx * s + dy * c)
}

internal fun selectionBoxHitMode(
    point: Offset,
    center: Offset,
    boxWidthPx: Float,
    boxHeightPx: Float,
    rotationDeg: Float,
    stemOffsetPx: Float,
    touchRadiusPx: Float
): SelectionHitMode {
    if (boxWidthPx <= 0f || boxHeightPx <= 0f || touchRadiusPx <= 0f) return SelectionHitMode.NONE
    val unrotated = rotateSelectionPoint(point, center, -rotationDeg)
    val hw = boxWidthPx / 2f
    val hh = boxHeightPx / 2f
    fun distSqTo(x: Float, y: Float): Float {
        val dx = unrotated.x - (center.x + x)
        val dy = unrotated.y - (center.y + y)
        return dx * dx + dy * dy
    }
    val r2 = touchRadiusPx * touchRadiusPx
    // Rotation dot first (28dp radius supplied by caller)
    val rotX = 0f
    val rotY = -hh - stemOffsetPx
    if (distSqTo(rotX, rotY) <= r2) return SelectionHitMode.ROTATE
    val scaleDots = listOf(
        -hw to -hh, hw to -hh, -hw to hh, hw to hh,
        -hw to 0f, hw to 0f, 0f to -hh, 0f to hh,
        0f to hh + stemOffsetPx
    )
    for ((x, y) in scaleDots) {
        if (distSqTo(x, y) <= r2) return SelectionHitMode.SCALE
    }
    val dx = abs(unrotated.x - center.x)
    val dy = abs(unrotated.y - center.y)
    if (dx <= hw && dy <= hh) return SelectionHitMode.MOVE
    return SelectionHitMode.NONE
}

private fun angleDeg(center: Offset, point: Offset): Float =
    (atan2(point.y - center.y, point.x - center.x) * 180f / PI.toFloat())

@Composable
fun InteractiveSelectionBox(
    centerX: Float,
    centerY: Float,
    widthFraction: Float,
    aspect: Float,
    rotationDeg: Float,
    label: String?,
    onTransform: (centerX: Float, centerY: Float, widthFraction: Float, rotationDeg: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val centerXState by rememberUpdatedState(centerX)
    val centerYState by rememberUpdatedState(centerY)
    val widthFractionState by rememberUpdatedState(widthFraction)
    val aspectState by rememberUpdatedState(aspect)
    val rotationState by rememberUpdatedState(rotationDeg)
    val onTransformState by rememberUpdatedState(onTransform)
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val contW = size.width.toFloat().coerceAtLeast(1f)
                    val contH = size.height.toFloat().coerceAtLeast(1f)
                    val stemPx = 36.dp.toPx()
                    val touchPx = 28.dp.toPx()
                    val centerPx = Offset(centerXState * contW, centerYState * contH)
                    val boxW = contW * widthFractionState
                    val boxH = if (aspectState > 0f) boxW / aspectState else boxW
                    val mode = selectionBoxHitMode(
                        point = down.position,
                        center = centerPx,
                        boxWidthPx = boxW,
                        boxHeightPx = boxH,
                        rotationDeg = rotationState,
                        stemOffsetPx = stemPx,
                        touchRadiusPx = touchPx
                    )
                    if (mode == SelectionHitMode.NONE) {
                        return@awaitEachGesture
                    }
                    down.consume()
                    var curCx = centerXState
                    var curCy = centerYState
                    var curWf = widthFractionState
                    var curRot = rotationState
                    var prevPos = down.position
                    var prevCentroid = down.position
                    var prevSpan = 0f
                    var prevAngle = 0f
                    var wasPinching = false
                    var lastSinglePos: Offset = down.position

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        pressed.forEach { it.consume() }
                        val cPx = Offset(curCx * contW, curCy * contH)
                        if (pressed.size >= 2) {
                            wasPinching = true
                            val a = pressed[0].position
                            val b = pressed[1].position
                            val centroid = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
                            val dx = b.x - a.x
                            val dy = b.y - a.y
                            val span = sqrt(dx * dx + dy * dy)
                            val ang = atan2(dy, dx)
                            if (prevSpan > 0f) {
                                val scale = pinchScaleFactor(prevSpan, span)
                                curWf = (curWf * scale).coerceIn(0.1f, 1.5f)
                                val cdx = centroid.x - prevCentroid.x
                                val cdy = centroid.y - prevCentroid.y
                                curCx = (curCx + cdx / contW).coerceIn(0f, 1f)
                                curCy = (curCy + cdy / contH).coerceIn(0f, 1f)
                                var rotDelta = (ang - prevAngle) * 180f / PI.toFloat()
                                rotDelta = normalizeSelectionDeg(rotDelta)
                                curRot = normalizeSelectionDeg(curRot + rotDelta)
                                onTransformState(curCx, curCy, curWf, curRot)
                            }
                            prevSpan = span
                            prevAngle = ang
                            prevCentroid = centroid
                            lastSinglePos = centroid
                        } else {
                            val pos = pressed[0].position
                            if (wasPinching) {
                                wasPinching = false
                                prevSpan = 0f
                                prevPos = pos
                                lastSinglePos = pos
                                prevCentroid = pos
                            } else {
                                when (mode) {
                                    SelectionHitMode.MOVE -> {
                                        val dx = pos.x - prevPos.x
                                        val dy = pos.y - prevPos.y
                                        curCx = (curCx + dx / contW).coerceIn(0f, 1f)
                                        curCy = (curCy + dy / contH).coerceIn(0f, 1f)
                                        onTransformState(curCx, curCy, curWf, curRot)
                                    }
                                    SelectionHitMode.SCALE -> {
                                        val prevDx = prevPos.x - cPx.x
                                        val prevDy = prevPos.y - cPx.y
                                        val prevDist = sqrt(prevDx * prevDx + prevDy * prevDy)
                                        val curDx = pos.x - cPx.x
                                        val curDy = pos.y - cPx.y
                                        val curDist = sqrt(curDx * curDx + curDy * curDy)
                                        if (prevDist > 1f && curDist > 0f) {
                                            curWf = (curWf * (curDist / prevDist)).coerceIn(0.1f, 1.5f)
                                            onTransformState(curCx, curCy, curWf, curRot)
                                        }
                                    }
                                    SelectionHitMode.ROTATE -> {
                                        val ang = normalizeSelectionDeg(angleDeg(cPx, pos) + 90f)
                                        curRot = ang
                                        onTransformState(curCx, curCy, curWf, curRot)
                                    }
                                    SelectionHitMode.NONE -> Unit
                                }
                                prevPos = pos
                                lastSinglePos = pos
                                prevCentroid = pos
                            }
                        }
                    }
                }
            }
    ) {
        val contWpx = with(density) { maxWidth.toPx() }
        val contHpx = with(density) { maxHeight.toPx() }
        val centerPxState = Offset(centerX * contWpx, centerY * contHpx)
        val boxWpx = contWpx * widthFraction
        val boxHpx = if (aspect > 0f) boxWpx / aspect else boxWpx
        val stemPx = with(density) { 36.dp.toPx() }
        val hw = boxWpx / 2f
        val hh = boxHpx / 2f

        fun rotated(localX: Float, localY: Float): Offset =
            rotateSelectionPoint(Offset(centerPxState.x + localX, centerPxState.y + localY), centerPxState, rotationDeg)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val topCenter = rotated(0f, -hh)
            val bottomCenter = rotated(0f, hh)
            val rotDot = rotated(0f, -hh - stemPx)
            val bottomDot = rotated(0f, hh + stemPx)
            val stemColor = Color.White.copy(alpha = 0.85f)
            // Thin stems
            drawLine(
                color = Color.Black.copy(alpha = 0.18f),
                start = Offset(topCenter.x, topCenter.y + 0.75f * density.density),
                end = Offset(rotDot.x, rotDot.y + 0.75f * density.density),
                strokeWidth = 2.5f * density.density
            )
            drawLine(
                color = Color.Black.copy(alpha = 0.18f),
                start = Offset(bottomCenter.x, bottomCenter.y + 0.75f * density.density),
                end = Offset(bottomDot.x, bottomDot.y + 0.75f * density.density),
                strokeWidth = 2.5f * density.density
            )
            drawLine(stemColor, topCenter, rotDot, strokeWidth = 1f * density.density)
            drawLine(stemColor, bottomCenter, bottomDot, strokeWidth = 1f * density.density)

            // Thin solid selection border with a subtle shadow underneath
            val path = Path().apply {
                val tl = rotated(-hw, -hh)
                val tr = rotated(hw, -hh)
                val br = rotated(hw, hh)
                val bl = rotated(-hw, hh)
                moveTo(tl.x, tl.y)
                lineTo(tr.x, tr.y)
                lineTo(br.x, br.y)
                lineTo(bl.x, bl.y)
                close()
            }
            drawPath(
                path = path,
                color = Color.Black.copy(alpha = 0.22f),
                style = Stroke(width = 3.5f * density.density)
            )
            drawPath(
                path = path,
                color = Color.White,
                style = Stroke(width = 1.5f * density.density)
            )

            // Compact CapCut-style handles: ~11dp white dots.
            // Hit testing above remains unchanged (28dp radius via touchPx).
            val dots = listOf(
                rotated(-hw, -hh), rotated(hw, -hh), rotated(hw, hh), rotated(-hw, hh),
                rotated(-hw, 0f), rotated(hw, 0f), topCenter, bottomCenter, rotDot, bottomDot
            )
            val dotRadius = 5.5f * density.density
            val borderRadius = dotRadius + 0.5f * density.density
            val shadowOffsetY = 0.75f * density.density
            dots.forEach { p ->
                drawCircle(
                    color = Color.Black.copy(alpha = 0.22f),
                    radius = borderRadius,
                    center = Offset(p.x, p.y + shadowOffsetY)
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.18f),
                    radius = borderRadius,
                    center = p
                )
                drawCircle(
                    color = Color.White,
                    radius = dotRadius,
                    center = p
                )
            }
        }

        if (label != null) {
            val topLeft = rotated(-hw, -hh)
            val ox = topLeft.x.roundToInt().coerceIn(0, (contWpx - 96f * density.density).toInt().coerceAtLeast(0))
            val oy = topLeft.y.roundToInt().coerceIn(0, (contHpx - 24f * density.density).toInt().coerceAtLeast(0))
            Box(
                modifier = Modifier
                    .offset { IntOffset(ox, oy) }
                    .widthIn(max = 96.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}
