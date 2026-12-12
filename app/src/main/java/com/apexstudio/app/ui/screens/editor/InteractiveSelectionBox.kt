package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private enum class SelectionMode { NONE, MOVE, SCALE, ROTATE }

private fun rotatePoint(point: Offset, center: Offset, deg: Float): Offset {
    val rad = Math.toRadians(deg.toDouble())
    val c = cos(rad).toFloat()
    val s = sin(rad).toFloat()
    val dx = point.x - center.x
    val dy = point.y - center.y
    return Offset(center.x + dx * c - dy * s, center.y + dx * s + dy * c)
}

private fun normalizeDeg(deg: Float): Float {
    var d = deg % 360f
    if (d > 180f) d -= 360f
    if (d < -180f) d += 360f
    return d
}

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
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var pointerPosition by remember { mutableStateOf(Offset.Zero) }
    var previousPointerPosition by remember { mutableStateOf(Offset.Zero) }
    var mode by remember { mutableStateOf(SelectionMode.NONE) }

    val currentCenterX by rememberUpdatedState(centerX)
    val currentCenterY by rememberUpdatedState(centerY)
    val currentWidthFraction by rememberUpdatedState(widthFraction)
    val currentAspect by rememberUpdatedState(aspect)
    val currentRotationDeg by rememberUpdatedState(rotationDeg)
    val currentOnTransform by rememberUpdatedState(onTransform)
    val currentContainerSize by rememberUpdatedState(containerSize)

    val density = LocalDensity.current
    val neonCyan = ApexPalette.NeonCyan
    val touchRadiusPx = with(density) { 28.dp.toPx() }
    val currentTouchRadiusPx by rememberUpdatedState(touchRadiusPx)
    val stemDistancePx = with(density) { 36.dp.toPx() }
    val currentStemDistancePx by rememberUpdatedState(stemDistancePx)
    val currentDensity by rememberUpdatedState(density)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        pointerPosition = offset
                        previousPointerPosition = offset
                        val size = currentContainerSize
                        if (size.width <= 0 || size.height <= 0) {
                            mode = SelectionMode.NONE
                        } else {
                            val cx = currentCenterX * size.width
                            val cy = currentCenterY * size.height
                            val center = Offset(cx, cy)
                            val boxW = currentWidthFraction * size.width
                            val safeAspect = if (currentAspect <= 0f) 1f else currentAspect
                            val boxH = boxW / safeAspect
                            val stem = currentStemDistancePx
                            val rot = currentRotationDeg

                            val unrotated = rotatePoint(offset, center, -rot)

                            val topCenter = Offset(cx, cy - boxH / 2f)
                            val bottomCenter = Offset(cx, cy + boxH / 2f)
                            val rotationDot = Offset(cx, cy - boxH / 2f - stem)
                            val bottomDot = Offset(cx, cy + boxH / 2f + stem)
                            val cornerDots = listOf(
                                Offset(cx - boxW / 2f, cy - boxH / 2f),
                                Offset(cx + boxW / 2f, cy - boxH / 2f),
                                Offset(cx - boxW / 2f, cy + boxH / 2f),
                                Offset(cx + boxW / 2f, cy + boxH / 2f)
                            )
                            val edgeDots = listOf(
                                Offset(cx - boxW / 2f, cy),
                                Offset(cx + boxW / 2f, cy),
                                topCenter,
                                bottomCenter
                            )
                            val scaleDots = cornerDots + edgeDots + bottomDot

                            fun dist(a: Offset, b: Offset): Float {
                                val dx = a.x - b.x
                                val dy = a.y - b.y
                                return sqrt(dx * dx + dy * dy)
                            }

                            mode = when {
                                dist(unrotated, rotationDot) <= currentTouchRadiusPx -> SelectionMode.ROTATE
                                scaleDots.any { dist(unrotated, it) <= currentTouchRadiusPx } -> SelectionMode.SCALE
                                abs(unrotated.x - cx) <= boxW / 2f && abs(unrotated.y - cy) <= boxH / 2f -> SelectionMode.MOVE
                                else -> SelectionMode.NONE
                            }
                        }
                    },
                    onDragEnd = { mode = SelectionMode.NONE },
                    onDragCancel = { mode = SelectionMode.NONE },
                    onDrag = { change, dragAmount ->
                        val size = currentContainerSize
                        val prevPos = pointerPosition
                        val newPos = prevPos + dragAmount
                        pointerPosition = newPos
                        previousPointerPosition = prevPos

                        if (mode == SelectionMode.NONE || size.width <= 0 || size.height <= 0) {
                            // Consume the drag but perform no transformation.
                            change.consume()
                        } else {
                            change.consume()
                            when (mode) {
                                SelectionMode.MOVE -> {
                                    val newCx = (currentCenterX + dragAmount.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val newCy = (currentCenterY + dragAmount.y / size.height.toFloat()).coerceIn(0f, 1f)
                                    currentOnTransform(newCx, newCy, currentWidthFraction, currentRotationDeg)
                                }
                                SelectionMode.SCALE -> {
                                    val centerPx = Offset(currentCenterX * size.width, currentCenterY * size.height)
                                    val prevDx = prevPos.x - centerPx.x
                                    val prevDy = prevPos.y - centerPx.y
                                    val prevDist = sqrt(prevDx * prevDx + prevDy * prevDy)
                                    val newDx = newPos.x - centerPx.x
                                    val newDy = newPos.y - centerPx.y
                                    val newDist = sqrt(newDx * newDx + newDy * newDy)
                                    if (prevDist > 1f && newDist > 0f) {
                                        val factor = newDist / prevDist
                                        val newWidth = (currentWidthFraction * factor).coerceIn(0.1f, 1.5f)
                                        currentOnTransform(currentCenterX, currentCenterY, newWidth, currentRotationDeg)
                                    } else {
                                        currentOnTransform(currentCenterX, currentCenterY, currentWidthFraction, currentRotationDeg)
                                    }
                                }
                                SelectionMode.ROTATE -> {
                                    val centerPx = Offset(currentCenterX * size.width, currentCenterY * size.height)
                                    val angleRad = atan2((newPos.y - centerPx.y).toDouble(), (newPos.x - centerPx.x).toDouble())
                                    val angleDeg = Math.toDegrees(angleRad).toFloat() + 90f
                                    val newRot = normalizeDeg(angleDeg)
                                    currentOnTransform(currentCenterX, currentCenterY, currentWidthFraction, newRot)
                                }
                                SelectionMode.NONE -> Unit
                            }
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val containerW = size.width
            val containerH = size.height
            if (containerW > 0f && containerH > 0f) {
                val centerPx = Offset(currentCenterX * containerW, currentCenterY * containerH)
                val boxW = currentWidthFraction * containerW
                val safeAspect = if (currentAspect <= 0f) 1f else currentAspect
                val boxH = boxW / safeAspect
                val rot = currentRotationDeg
                val stemPx = 36f * currentDensity.density
                val strokeW = 2f * currentDensity.density
                val dotR = 7f * currentDensity.density
                val neon = neonCyan

                val unrotatedDots = listOf(
                    Offset(centerPx.x - boxW / 2f, centerPx.y - boxH / 2f),
                    Offset(centerPx.x + boxW / 2f, centerPx.y - boxH / 2f),
                    Offset(centerPx.x - boxW / 2f, centerPx.y + boxH / 2f),
                    Offset(centerPx.x + boxW / 2f, centerPx.y + boxH / 2f),
                    Offset(centerPx.x - boxW / 2f, centerPx.y),
                    Offset(centerPx.x + boxW / 2f, centerPx.y),
                    Offset(centerPx.x, centerPx.y - boxH / 2f),
                    Offset(centerPx.x, centerPx.y + boxH / 2f),
                    Offset(centerPx.x, centerPx.y - boxH / 2f - stemPx),
                    Offset(centerPx.x, centerPx.y + boxH / 2f + stemPx)
                )
                val rotatedDots = unrotatedDots.map { rotatePoint(it, centerPx, rot) }
                val topCenterRot = rotatedDots[6]
                val rotationDotRot = rotatedDots[8]
                val bottomCenterRot = rotatedDots[7]
                val bottomDotRot = rotatedDots[9]

                // Stems
                drawLine(
                    color = neon,
                    start = topCenterRot,
                    end = rotationDotRot,
                    strokeWidth = strokeW
                )
                drawLine(
                    color = neon,
                    start = bottomCenterRot,
                    end = bottomDotRot,
                    strokeWidth = strokeW
                )

                // Dashed border
                withTransform({
                    rotate(rot, centerPx)
                }) {
                    drawRect(
                        color = neon,
                        topLeft = Offset(centerPx.x - boxW / 2f, centerPx.y - boxH / 2f),
                        size = Size(boxW, boxH),
                        style = Stroke(
                            width = strokeW,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                        )
                    )
                }

                // 10 dots: white fill with neon ring
                rotatedDots.forEach { dot ->
                    drawCircle(color = Color.White, radius = dotR, center = dot)
                    drawCircle(
                        color = neon,
                        radius = dotR,
                        center = dot,
                        style = Stroke(width = strokeW)
                    )
                }
            }
        }

        if (label != null && containerSize.width > 0 && containerSize.height > 0) {
            val centerPx = Offset(centerX * containerSize.width, centerY * containerSize.height)
            val boxW = widthFraction * containerSize.width
            val safeAspect = if (aspect <= 0f) 1f else aspect
            val boxH = boxW / safeAspect
            val topLeftUnrotated = Offset(centerPx.x - boxW / 2f, centerPx.y - boxH / 2f)
            val topLeft = rotatePoint(topLeftUnrotated, centerPx, rotationDeg)
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = topLeft.x.roundToInt(),
                            y = topLeft.y.roundToInt()
                        )
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .background(ApexPalette.BgElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = label,
                    color = ApexPalette.TextPrimary,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}
