package com.apexstudio.app.ui.screens.editor

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.apexstudio.app.data.ar.AiArEffectsRegistry
import com.apexstudio.app.data.ar.AiArRenderMapper
import com.apexstudio.app.data.ar.AiArRenderMode
import com.apexstudio.app.data.ar.ArFilterCatalog
import com.apexstudio.app.data.ar.DetectedFaceData
import kotlin.math.sin
import kotlin.random.Random

/**
 * Live AR/AI Face Filter & Festival Overlay renderer.
 * Accurately tracks detected facial landmarks (or centered anchor) in real-time,
 * applying beauty smoothing, anime features, retro optics, and handcrafted festival arches.
 */
@Composable
fun ArFaceFilterOverlay(
    filterId: String?,
    intensity: Float,
    customText: String,
    detectedFace: DetectedFaceData? = null,
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (filterId == null || intensity <= 0f) return

    val context = LocalContext.current
    // AI/AR 644 pack effect: same render params the export shader
    // uses. Manifest parse happens off the main thread; params are
    // computed once per effect, never per frame.
    val packSpec by produceState<com.apexstudio.app.data.ar.ArEffectSpec?>(
        initialValue = null,
        key1 = filterId
    ) {
        value = if (AiArEffectsRegistry.isPackEffectId(filterId)) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                AiArEffectsRegistry.byId(context, filterId)
            }
        } else {
            null
        }
    }
    val packParams = remember(packSpec) {
        packSpec?.let { AiArRenderMapper.paramsFor(it) }
    }
    // Lens Browser 1632: preview approximates the lens look from its
    // accent/category/params (same approach as the 644 pack); export
    // runs the lens's own GLSL exactly.
    val lensSpec by produceState<com.apexstudio.app.data.lens.LensSpec?>(
        initialValue = null,
        key1 = filterId
    ) {
        value = if (com.apexstudio.app.data.lens.LensRegistry.isLensId(filterId)) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { com.apexstudio.app.data.lens.LensRegistry.byId(context, filterId) }.getOrNull()
            }
        } else {
            null
        }
    }
    val filter = ArFilterCatalog.getFilterById(filterId)
    if (filter == null && packSpec == null && lensSpec == null) return
    val clampedIntensity = intensity.coerceIn(0f, 1f)
    val face = detectedFace ?: DetectedFaceData.DEFAULT

    // Infinite animation ticker for natural organic movement (flame flicker, bell swing, sparkle pulse)
    val infiniteTransition = rememberInfiniteTransition(label = "ar_anim")
    val ticker by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ar_ticker"
    )

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Face coordinates translated to Canvas pixels
            val leftEyeX = face.normLeftEye.x * w
            val leftEyeY = face.normLeftEye.y * h
            val rightEyeX = face.normRightEye.x * w
            val rightEyeY = face.normRightEye.y * h
            val eyeDist = kotlin.math.abs(rightEyeX - leftEyeX).coerceAtLeast(40f)
            val eyeRadius = eyeDist * 0.28f

            val faceCenterX = (face.normBoundsLeft + face.normBoundsRight) / 2f * w
            val faceCenterY = (face.normBoundsTop + face.normBoundsBottom) / 2f * h
            val faceRadiusX = (face.normBoundsRight - face.normBoundsLeft) / 2f * w
            val faceRadiusY = (face.normBoundsBottom - face.normBoundsTop) / 2f * h

            val activeLens = lensSpec
            if (activeLens != null) {
                val accent = Color(activeLens.accent)
                val pulse = 0.75f + 0.25f * sin(ticker * 6.28318f)
                // Full-frame lens grade wash + vignette ring + face glow,
                // strength from the manual intensity slider.
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.28f * clampedIntensity * pulse),
                            accent.copy(alpha = 0.10f * clampedIntensity),
                            Color.Transparent
                        ),
                        center = Offset(faceCenterX, faceCenterY),
                        radius = maxOf(w, h) * 0.75f
                    ),
                    size = Size(w, h),
                    blendMode = BlendMode.Screen
                )
                // No face-oval stroke (Prince, 17 Dec 2026): with no
                // detected face the DEFAULT bounds (0.2..0.8 x
                // 0.2..0.9) drew a huge cyan ellipse over the whole
                // preview in every screenshot, and the ring is not in
                // the export GLSL either — preview must equal export.
                // Eye sparkles only on a REAL detected face, never on
                // the centred default anchor.
                if (detectedFace != null) listOf(
                    Offset(leftEyeX, leftEyeY), Offset(rightEyeX, rightEyeY)
                ).forEach { eye ->
                    drawCircle(
                        color = accent.copy(alpha = 0.8f * clampedIntensity),
                        radius = eyeRadius * 0.22f * pulse,
                        center = eye,
                        blendMode = BlendMode.Screen
                    )
                }
            } else if (packSpec != null && packParams != null) {
                val activePackSpec = packSpec!!
                drawAiArPackEffect(
                    params = packParams,
                    accent = Color(activePackSpec.accent),
                    blend = activePackSpec.blend,
                    intensity = clampedIntensity,
                    ticker = ticker,
                    leftEye = Offset(leftEyeX, leftEyeY),
                    rightEye = Offset(rightEyeX, rightEyeY),
                    eyeDist = eyeDist,
                    faceCenter = Offset(faceCenterX, faceCenterY),
                    faceRadiusX = faceRadiusX,
                    faceRadiusY = faceRadiusY
                )
            } else when (filter!!.id) {
                // 1. Beauty Smoothing
                "ar_beauty_smooth" -> {
                    // Soft porcelain skin glow centered on face
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFECEE).copy(alpha = 0.35f * clampedIntensity),
                                Color(0xFFFFDDE2).copy(alpha = 0.20f * clampedIntensity),
                                Color.Transparent
                            ),
                            center = Offset(faceCenterX, faceCenterY),
                            radius = faceRadiusY * 1.1f
                        ),
                        topLeft = Offset(faceCenterX - faceRadiusX * 1.1f, faceCenterY - faceRadiusY * 1.1f),
                        size = Size(faceRadiusX * 2.2f, faceRadiusY * 2.2f),
                        blendMode = BlendMode.Screen
                    )
                }

                // 2. Skin Retouch
                "ar_skin_retouch" -> {
                    // Warm radiant peach skin tone
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFB899).copy(alpha = 0.32f * clampedIntensity),
                                Color(0xFFFF9E7A).copy(alpha = 0.15f * clampedIntensity),
                                Color.Transparent
                            ),
                            center = Offset(faceCenterX, faceCenterY),
                            radius = faceRadiusY * 1.15f
                        ),
                        topLeft = Offset(faceCenterX - faceRadiusX * 1.1f, faceCenterY - faceRadiusY * 1.1f),
                        size = Size(faceRadiusX * 2.2f, faceRadiusY * 2.2f),
                        blendMode = BlendMode.ColorDodge
                    )
                }

                // 3. Face Slimming
                "ar_face_slimming" -> {
                    // Subtle contour shading around the lower jawline
                    val jawY = faceCenterY + faceRadiusY * 0.3f
                    val jawW = faceRadiusX * 1.4f
                    val jawH = faceRadiusY * 0.9f
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFF382015).copy(alpha = 0.22f * clampedIntensity),
                                Color(0xFF1E100A).copy(alpha = 0.40f * clampedIntensity)
                            ),
                            center = Offset(faceCenterX, jawY),
                            radius = jawW
                        ),
                        topLeft = Offset(faceCenterX - jawW, jawY - jawH * 0.5f),
                        size = Size(jawW * 2f, jawH),
                        blendMode = BlendMode.Multiply
                    )
                    // Chin highlight
                    val chinY = faceCenterY + faceRadiusY * 0.82f
                    drawCircle(
                        color = Color(0xFFFFFAEE).copy(alpha = 0.35f * clampedIntensity),
                        radius = 16f,
                        center = Offset(faceCenterX, chinY),
                        blendMode = BlendMode.Screen
                    )
                }

                // 4. Anime Big Eyes
                "ar_big_eyes" -> {
                    val pulse = 1f + sin(ticker * Math.PI.toFloat() * 2f) * 0.08f
                    val r = eyeRadius * pulse

                    // Left Eye Sparkle & Iris Glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF00E5FF).copy(alpha = 0.45f * clampedIntensity),
                                Color(0xFF38BDF8).copy(alpha = 0.25f * clampedIntensity),
                                Color.Transparent
                            ),
                            center = Offset(leftEyeX, leftEyeY),
                            radius = r * 1.6f
                        ),
                        center = Offset(leftEyeX, leftEyeY),
                        radius = r * 1.6f,
                        blendMode = BlendMode.Screen
                    )
                    // Anime Star Twinkle
                    drawSparkleStar(Offset(leftEyeX - r * 0.35f, leftEyeY - r * 0.35f), r * 0.55f, clampedIntensity)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.90f * clampedIntensity),
                        radius = r * 0.22f,
                        center = Offset(leftEyeX + r * 0.30f, leftEyeY + r * 0.25f)
                    )

                    // Right Eye Sparkle & Iris Glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF00E5FF).copy(alpha = 0.45f * clampedIntensity),
                                Color(0xFF38BDF8).copy(alpha = 0.25f * clampedIntensity),
                                Color.Transparent
                            ),
                            center = Offset(rightEyeX, rightEyeY),
                            radius = r * 1.6f
                        ),
                        center = Offset(rightEyeX, rightEyeY),
                        radius = r * 1.6f,
                        blendMode = BlendMode.Screen
                    )
                    drawSparkleStar(Offset(rightEyeX - r * 0.35f, rightEyeY - r * 0.35f), r * 0.55f, clampedIntensity)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.90f * clampedIntensity),
                        radius = r * 0.22f,
                        center = Offset(rightEyeX + r * 0.30f, rightEyeY + r * 0.25f)
                    )
                }

                // 5. Cartoon / Anime Style
                "ar_cartoon_anime" -> {
                    // Anime rosy cheek blush
                    val cheekRadius = eyeDist * 0.38f
                    val leftCheekX = leftEyeX - eyeDist * 0.15f
                    val rightCheekX = rightEyeX + eyeDist * 0.15f
                    val cheekY = (leftEyeY + rightEyeY) / 2f + eyeDist * 0.50f

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFF5277).copy(alpha = 0.45f * clampedIntensity),
                                Color.Transparent
                            ),
                            center = Offset(leftCheekX, cheekY),
                            radius = cheekRadius
                        ),
                        center = Offset(leftCheekX, cheekY),
                        radius = cheekRadius,
                        blendMode = BlendMode.Screen
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFF5277).copy(alpha = 0.45f * clampedIntensity),
                                Color.Transparent
                            ),
                            center = Offset(rightCheekX, cheekY),
                            radius = cheekRadius
                        ),
                        center = Offset(rightCheekX, cheekY),
                        radius = cheekRadius,
                        blendMode = BlendMode.Screen
                    )

                    // Three cute blush line marks on cheeks
                    for (i in -1..1) {
                        drawLine(
                            color = Color(0xFFFF1744).copy(alpha = 0.55f * clampedIntensity),
                            start = Offset(leftCheekX + i * 8f - 6f, cheekY - 4f),
                            end = Offset(leftCheekX + i * 8f + 6f, cheekY + 4f),
                            strokeWidth = 2.5f,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = Color(0xFFFF1744).copy(alpha = 0.55f * clampedIntensity),
                            start = Offset(rightCheekX + i * 8f - 6f, cheekY - 4f),
                            end = Offset(rightCheekX + i * 8f + 6f, cheekY + 4f),
                            strokeWidth = 2.5f,
                            cap = StrokeCap.Round
                        )
                    }

                    // Anime forehead sparkle
                    drawSparkleStar(Offset(faceCenterX, leftEyeY - eyeDist * 0.7f), eyeDist * 0.35f, clampedIntensity)
                }

                // 6. Cyber Glitch Visor
                "ar_cyber_visor" -> {
                    val visorW = eyeDist * 2.5f
                    val visorH = eyeDist * 0.75f
                    val visorTop = (leftEyeY + rightEyeY) / 2f - visorH * 0.45f
                    val visorLeft = faceCenterX - visorW / 2f

                    // Glowing Neon Cyan Visor Strip
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color(0xFF00E5FF).copy(alpha = 0.25f * clampedIntensity),
                                Color(0xFF00E5FF).copy(alpha = 0.65f * clampedIntensity),
                                Color(0xFF00E5FF).copy(alpha = 0.25f * clampedIntensity)
                            )
                        ),
                        topLeft = Offset(visorLeft, visorTop),
                        size = Size(visorW, visorH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
                        blendMode = BlendMode.Screen
                    )
                    // Visor Border
                    drawRoundRect(
                        color = Color(0xFF00E5FF).copy(alpha = 0.85f * clampedIntensity),
                        topLeft = Offset(visorLeft, visorTop),
                        size = Size(visorW, visorH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
                        style = Stroke(width = 2f)
                    )
                    // Grid scanlines inside visor
                    val scanY = visorTop + (ticker * visorH)
                    drawLine(
                        color = Color.White.copy(alpha = 0.90f * clampedIntensity),
                        start = Offset(visorLeft + 4f, scanY),
                        end = Offset(visorLeft + visorW - 4f, scanY),
                        strokeWidth = 2f
                    )
                    // Target crosshairs
                    drawCircle(
                        color = Color(0xFF00E5FF).copy(alpha = 0.95f * clampedIntensity),
                        radius = 8f,
                        center = Offset(leftEyeX, leftEyeY),
                        style = Stroke(width = 1.5f)
                    )
                    drawCircle(
                        color = Color(0xFF00E5FF).copy(alpha = 0.95f * clampedIntensity),
                        radius = 8f,
                        center = Offset(rightEyeX, rightEyeY),
                        style = Stroke(width = 1.5f)
                    )
                }

                // Sunglasses: dark lenses + bridge + temples on the eye line.
                "ar_sunglasses" -> {
                    val lensW = eyeDist * 0.92f
                    val lensH = eyeDist * 0.62f
                    val cy = (leftEyeY + rightEyeY) / 2f
                    val alpha = clampedIntensity
                    listOf(leftEyeX, rightEyeX).forEach { ex ->
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color(0xFF1F2937).copy(alpha = 0.92f * alpha),
                                    Color(0xFF030712).copy(alpha = 0.96f * alpha)
                                )
                            ),
                            topLeft = Offset(ex - lensW / 2f, cy - lensH / 2f),
                            size = Size(lensW, lensH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                                lensH * 0.38f, lensH * 0.38f
                            )
                        )
                        // Glass shine streak.
                        drawLine(
                            color = Color.White.copy(alpha = 0.35f * alpha),
                            start = Offset(ex - lensW * 0.28f, cy + lensH * 0.30f),
                            end = Offset(ex + lensW * 0.05f, cy - lensH * 0.32f),
                            strokeWidth = lensH * 0.10f
                        )
                    }
                    // Bridge + temple arms.
                    drawLine(
                        color = Color(0xFF030712).copy(alpha = 0.96f * alpha),
                        start = Offset(leftEyeX + lensW / 2f, cy - lensH * 0.18f),
                        end = Offset(rightEyeX - lensW / 2f, cy - lensH * 0.18f),
                        strokeWidth = lensH * 0.14f
                    )
                    drawLine(
                        color = Color(0xFF030712).copy(alpha = 0.9f * alpha),
                        start = Offset(leftEyeX - lensW / 2f, cy - lensH * 0.22f),
                        end = Offset(leftEyeX - lensW * 0.95f, cy - lensH * 0.34f),
                        strokeWidth = lensH * 0.12f
                    )
                    drawLine(
                        color = Color(0xFF030712).copy(alpha = 0.9f * alpha),
                        start = Offset(rightEyeX + lensW / 2f, cy - lensH * 0.22f),
                        end = Offset(rightEyeX + lensW * 0.95f, cy - lensH * 0.34f),
                        strokeWidth = lensH * 0.12f
                    )
                }

                // 7. Portrait Bokeh Blur
                "ar_bokeh_blur" -> {
                    // Simulates optical lens background blur with clear focal face center
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.25f to Color.Transparent,
                                0.55f to Color(0xFF101018).copy(alpha = 0.35f * clampedIntensity),
                                0.85f to Color(0xFF0A0A10).copy(alpha = 0.70f * clampedIntensity)
                            ),
                            center = Offset(faceCenterX, faceCenterY),
                            radius = (w * 0.65f)
                        ),
                        size = Size(w, h),
                        blendMode = BlendMode.Multiply
                    )
                    // Bokeh light orbs in background
                    val rng = Random(42)
                    for (i in 0 until 14) {
                        val bx = rng.nextFloat() * w
                        val by = rng.nextFloat() * h
                        val br = rng.nextFloat() * 26f + 14f
                        val bAlpha = (rng.nextFloat() * 0.25f + 0.10f) * clampedIntensity
                        drawCircle(
                            color = Color(0xFFFFEECC).copy(alpha = bAlpha),
                            radius = br,
                            center = Offset(bx, by),
                            blendMode = BlendMode.Screen
                        )
                    }
                }

                // 8. Retro Camera Grain & Viewfinder
                "ar_retro_grain" -> {
                    // Vintage 35mm Analog Grain
                    val rng = Random((ticker * 100).toInt())
                    val dotCount = (140 * clampedIntensity).toInt()
                    for (i in 0 until dotCount) {
                        val gx = rng.nextFloat() * w
                        val gy = rng.nextFloat() * h
                        drawCircle(
                            color = Color.White.copy(alpha = 0.18f * clampedIntensity),
                            radius = rng.nextFloat() * 1.5f + 0.5f,
                            center = Offset(gx, gy)
                        )
                    }
                    // Viewfinder corner marks
                    val cornerLen = 28f
                    val pad = 24f
                    val strokeCol = Color.White.copy(alpha = 0.60f * clampedIntensity)
                    // Top-Left
                    drawLine(strokeCol, Offset(pad, pad), Offset(pad + cornerLen, pad), strokeWidth = 2f)
                    drawLine(strokeCol, Offset(pad, pad), Offset(pad, pad + cornerLen), strokeWidth = 2f)
                    // Top-Right
                    drawLine(strokeCol, Offset(w - pad, pad), Offset(w - pad - cornerLen, pad), strokeWidth = 2f)
                    drawLine(strokeCol, Offset(w - pad, pad), Offset(w - pad, pad + cornerLen), strokeWidth = 2f)
                    // Bottom-Left
                    drawLine(strokeCol, Offset(pad, h - pad), Offset(pad + cornerLen, h - pad), strokeWidth = 2f)
                    drawLine(strokeCol, Offset(pad, h - pad), Offset(pad, h - pad - cornerLen), strokeWidth = 2f)
                    // Bottom-Right
                    drawLine(strokeCol, Offset(w - pad, h - pad), Offset(w - pad - cornerLen, h - pad), strokeWidth = 2f)
                    drawLine(strokeCol, Offset(w - pad, h - pad), Offset(w - pad, h - pad - cornerLen), strokeWidth = 2f)

                    // Center Focus Reticle
                    drawCircle(
                        color = strokeCol,
                        radius = 18f,
                        center = Offset(w / 2f, h / 2f),
                        style = Stroke(width = 1.5f)
                    )
                }

                // 9. Ganesh Chaturthi Festival Frame
                "ar_ganesh_chaturthi" -> {
                    drawFestivalTempleFrame(w, h, clampedIntensity, ticker)
                }

                // 10. Diya & Floral Garland Frame
                "ar_diya_flower" -> {
                    drawDiyaFloralFrame(w, h, clampedIntensity, ticker)
                }

                // 11. Sacred Lotus Temple Aura
                "ar_temple_lotus" -> {
                    drawLotusTempleAura(w, h, faceCenterX, faceCenterY, clampedIntensity, ticker)
                }

                // 12. Warm Golden Glow
                "ar_warm_glow" -> {
                    // Sun-kissed warm radiance blooming from the face anchor.
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFD66B).copy(alpha = 0.30f * clampedIntensity),
                                Color(0xFFFF9E4B).copy(alpha = 0.16f * clampedIntensity),
                                Color.Transparent
                            ),
                            center = Offset(faceCenterX, faceCenterY),
                            radius = w * 0.45f
                        ),
                        size = Size(w, h),
                        blendMode = BlendMode.Screen
                    )
                    // Warm vignette around the edges.
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.55f to Color.Transparent,
                                1.0f to Color(0xFF7A3A00).copy(alpha = 0.28f * clampedIntensity)
                            ),
                            center = Offset(faceCenterX, faceCenterY),
                            radius = w * 0.62f
                        ),
                        size = Size(w, h),
                        blendMode = BlendMode.Multiply
                    )
                }

                // 13. Face Zoom Pulse
                "ar_face_zoom_pulse" -> {
                    // Beat-synced pulse rings radiating from the face anchor
                    // (the export bakes the actual zoom pulse into the frames).
                    val beat = (0.5f + 0.5f * sin(ticker * Math.PI.toFloat() * 2f))
                    for (i in 0 until 3) {
                        val phase = (ticker + i / 3f) % 1f
                        val ringR = faceRadiusX * 1.1f + phase * faceRadiusX * 1.8f
                        drawCircle(
                            color = Color(0xFF00E5FF).copy(alpha = (1f - phase) * 0.45f * clampedIntensity),
                            radius = ringR,
                            center = Offset(faceCenterX, faceCenterY),
                            style = Stroke(width = 2.5f)
                        )
                    }
                    // Centre beat flash.
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.25f * beat * clampedIntensity),
                                Color.Transparent
                            ),
                            center = Offset(faceCenterX, faceCenterY),
                            radius = faceRadiusX * 1.4f
                        ),
                        center = Offset(faceCenterX, faceCenterY),
                        radius = faceRadiusX * 1.4f,
                        blendMode = BlendMode.Screen
                    )
                }
            }
        }

        // --- FESTIVAL GREETING EDITABLE BANNER OVERLAY ---
        if (filter?.hasEditableText == true) {
            val greeting = if (customText.isNotBlank()) customText else filter!!.defaultGreetingText
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 36.dp, start = 20.dp, end = 20.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color(0xFF781E08).copy(alpha = 0.90f * clampedIntensity),
                                Color(0xFFC2410C).copy(alpha = 0.95f * clampedIntensity),
                                Color(0xFF781E08).copy(alpha = 0.90f * clampedIntensity)
                            )
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        brush = Brush.horizontalGradient(
                            listOf(Color(0xFFFFD700), Color(0xFFFFA000), Color(0xFFFFD700))
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "✨ $greeting ✨",
                        color = Color(0xFFFFFDFA),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        fontFamily = FontFamily.SansSerif
                    )
                }
            }
        }

        // Retro Date Stamp for Retro 35mm
        if (filter?.id == "ar_retro_grain") {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 16.dp, end = 20.dp)
            ) {
                Text(
                    text = "'98 09 18",
                    color = Color(0xFFFF8C00).copy(alpha = 0.85f * clampedIntensity),
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// Sparkle Star 4-Point shape for Anime & Big Eyes
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSparkleStar(
    center: Offset,
    size: Float,
    intensity: Float
) {
    val path = Path().apply {
        moveTo(center.x, center.y - size)
        quadraticTo(center.x, center.y, center.x + size, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + size)
        quadraticTo(center.x, center.y, center.x - size, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - size)
        close()
    }
    drawPath(
        path = path,
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.95f * intensity),
                Color(0xFFFFE082).copy(alpha = 0.65f * intensity),
                Color.Transparent
            ),
            center = center,
            radius = size * 1.2f
        )
    )
}

// Sacred Ganesh Chaturthi Arch, Swaying Temple Bells, & Earthen Diyas
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFestivalTempleFrame(
    w: Float,
    h: Float,
    intensity: Float,
    ticker: Float
) {
    // 1. Top Sacred Temple Dome & Arch
    val archHeight = 44f
    drawRect(
        brush = Brush.verticalGradient(
            listOf(
                Color(0xFFFFD700).copy(alpha = 0.45f * intensity),
                Color(0xFFEA580C).copy(alpha = 0.25f * intensity),
                Color.Transparent
            )
        ),
        size = Size(w, archHeight * 2f),
        blendMode = BlendMode.Screen
    )

    // Golden Temple Arch filigree line
    drawLine(
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, Color(0xFFFFD700).copy(alpha = 0.95f * intensity), Color.Transparent)
        ),
        start = Offset(0f, 6f),
        end = Offset(w, 6f),
        strokeWidth = 3f
    )

    // 2. Hanging Golden Temple Bells (Swaying with ticker)
    val swingAngle = sin(ticker * Math.PI.toFloat() * 2f) * 8f
    drawTempleBell(Offset(w * 0.16f, 10f), 26f, swingAngle, intensity)
    drawTempleBell(Offset(w * 0.84f, 10f), 26f, -swingAngle, intensity)

    // 3. Earthen Clay Diyas with Flickering Warm Flame in Bottom Corners
    val flameFlicker = sin(ticker * Math.PI.toFloat() * 6f) * 4f
    drawDiyaLamp(Offset(36f, h - 34f), flameFlicker, intensity)
    drawDiyaLamp(Offset(w - 36f, h - 34f), -flameFlicker, intensity)
}

// Diya & Floral Garland Frame
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDiyaFloralFrame(
    w: Float,
    h: Float,
    intensity: Float,
    ticker: Float
) {
    // Top Marigold Garland (Alternating Orange & Yellow floral beads)
    val beadCount = 18
    val step = w / beadCount
    for (i in 0..beadCount) {
        val bx = i * step
        val by = 16f + sin((i.toFloat() / beadCount) * Math.PI.toFloat()) * 12f
        val isYellow = i % 2 == 0
        drawCircle(
            color = if (isYellow) Color(0xFFFFD700).copy(alpha = 0.90f * intensity)
            else Color(0xFFF97316).copy(alpha = 0.90f * intensity),
            radius = 7.5f,
            center = Offset(bx, by)
        )
        // Garland bead highlight
        drawCircle(
            color = Color.White.copy(alpha = 0.70f * intensity),
            radius = 2.5f,
            center = Offset(bx - 2f, by - 2f)
        )
    }

    // Corner Diyas
    val flameFlicker = sin(ticker * Math.PI.toFloat() * 5f) * 3f
    drawDiyaLamp(Offset(32f, h - 32f), flameFlicker, intensity)
    drawDiyaLamp(Offset(w - 32f, h - 32f), flameFlicker, intensity)

    // Sparkle dust rising from lamps
    val rng = Random(88)
    for (i in 0 until 12) {
        val sx = rng.nextFloat() * w
        val sy = h - (rng.nextFloat() * 120f + 30f)
        drawCircle(
            color = Color(0xFFFFE082).copy(alpha = (rng.nextFloat() * 0.5f + 0.3f) * intensity),
            radius = rng.nextFloat() * 2f + 1f,
            center = Offset(sx, sy)
        )
    }
}

// Lotus Temple Sacred Aura
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLotusTempleAura(
    w: Float,
    h: Float,
    faceCenterX: Float,
    faceCenterY: Float,
    intensity: Float,
    ticker: Float
) {
    // Lotus bloom crown above head
    val crownY = (faceCenterY - 140f).coerceAtLeast(36f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFD700).copy(alpha = 0.50f * intensity),
                Color(0xFFF97316).copy(alpha = 0.20f * intensity),
                Color.Transparent
            ),
            center = Offset(faceCenterX, crownY),
            radius = 55f
        ),
        center = Offset(faceCenterX, crownY),
        radius = 55f,
        blendMode = BlendMode.Screen
    )

    // Lotus petals
    for (deg in listOf(-35f, -18f, 0f, 18f, 35f)) {
        val rad = Math.toRadians(deg.toDouble())
        val px = faceCenterX + (sin(rad) * 28f).toFloat()
        val py = crownY - (kotlin.math.cos(rad) * 28f).toFloat()
        drawCircle(
            color = Color(0xFFFF80AB).copy(alpha = 0.85f * intensity),
            radius = 6f,
            center = Offset(px, py)
        )
    }

    // Sacred Tilak / Bindi on forehead
    val tilakY = faceCenterY - 45f
    drawCircle(
        color = Color(0xFFDC2626).copy(alpha = 0.90f * intensity),
        radius = 4f,
        center = Offset(faceCenterX, tilakY)
    )
}

// Draw realistic earthen clay Diya lamp with glowing warm flame
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDiyaLamp(
    center: Offset,
    flameFlicker: Float,
    intensity: Float
) {
    // Clay base bowl
    val bowlW = 32f
    val bowlH = 14f
    drawArc(
        brush = Brush.verticalGradient(
            listOf(Color(0xFFB45309), Color(0xFF78350F))
        ),
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(center.x - bowlW / 2f, center.y),
        size = Size(bowlW, bowlH)
    )
    // Diya golden rim
    drawLine(
        color = Color(0xFFFFD700).copy(alpha = 0.90f * intensity),
        start = Offset(center.x - bowlW / 2f, center.y),
        end = Offset(center.x + bowlW / 2f, center.y),
        strokeWidth = 2.5f
    )

    // Warm animated flame
    val flameTipY = center.y - 20f + flameFlicker
    val flamePath = Path().apply {
        moveTo(center.x, flameTipY)
        quadraticTo(center.x + 8f, center.y - 8f, center.x, center.y)
        quadraticTo(center.x - 8f, center.y - 8f, center.x, flameTipY)
        close()
    }
    // Flame glow halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFEA00).copy(alpha = 0.65f * intensity),
                Color(0xFFFF9100).copy(alpha = 0.35f * intensity),
                Color.Transparent
            ),
            center = Offset(center.x, center.y - 10f),
            radius = 28f
        ),
        center = Offset(center.x, center.y - 10f),
        radius = 28f,
        blendMode = BlendMode.Screen
    )
    // Core flame body
    drawPath(
        path = flamePath,
        brush = Brush.verticalGradient(
            listOf(Color(0xFFFFFFFF), Color(0xFFFFD600), Color(0xFFFF6D00))
        )
    )
}

// Draw sacred golden temple bell with hanging chain
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTempleBell(
    topAnchor: Offset,
    bellSize: Float,
    swingDeg: Float,
    intensity: Float
) {
    // Hanging golden chain
    drawLine(
        color = Color(0xFFFFD700).copy(alpha = 0.90f * intensity),
        start = topAnchor,
        end = Offset(topAnchor.x + swingDeg * 0.4f, topAnchor.y + 24f),
        strokeWidth = 2f
    )
    val bellCenter = Offset(topAnchor.x + swingDeg * 0.4f, topAnchor.y + 32f)

    // Bell body
    drawArc(
        brush = Brush.verticalGradient(
            listOf(Color(0xFFFFD700), Color(0xFFD97706), Color(0xFF78350F))
        ),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(bellCenter.x - bellSize / 2f, bellCenter.y - bellSize * 0.4f),
        size = Size(bellSize, bellSize * 0.8f)
    )
    // Bell bottom lip
    drawOval(
        color = Color(0xFFFFD700).copy(alpha = 0.95f * intensity),
        topLeft = Offset(bellCenter.x - bellSize / 2f, bellCenter.y + bellSize * 0.35f),
        size = Size(bellSize, 4f)
    )
    // Clapper bead
    drawCircle(
        color = Color(0xFF78350F),
        radius = 3.5f,
        center = Offset(bellCenter.x - swingDeg * 0.3f, bellCenter.y + bellSize * 0.5f)
    )
}

/**
 * Preview renderer for the AI/AR 644 pack. Draws the same mode /
 * variant / accent / face geometry that [com.apexstudio.app.data.ar.ArFaceGlEffect]
 * bakes into the export with GLSL, so the preview shows the real look
 * of the tapped card (Canvas approximation of the shader, exactly
 * like the 14 built-in AR presets above).
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAiArPackEffect(
    params: com.apexstudio.app.data.ar.AiArRenderParams,
    accent: Color,
    blend: com.apexstudio.app.data.ar.ArBlend =
        com.apexstudio.app.data.ar.ArBlend.NORMAL,
    intensity: Float,
    ticker: Float,
    leftEye: Offset,
    rightEye: Offset,
    eyeDist: Float,
    faceCenter: Offset,
    faceRadiusX: Float,
    faceRadiusY: Float
) {
    val w = size.width
    val h = size.height
    val a = intensity.coerceIn(0f, 1f)
    val glowA = (0.25f + 0.55f * params.glow) * a
    when (params.mode) {
        AiArRenderMode.GLASSES -> {
            val lensW = eyeDist * 0.92f
            val lensH = eyeDist * 0.62f
            val dark = Color(0xFF0B0F16).copy(alpha = 0.88f * a)
            val tint = accent.copy(alpha = 0.45f * a)
            if (params.variant == 3 || params.variant == 4) {
                // Visor / shield: one band across both eyes.
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(dark, tint, dark)),
                    topLeft = Offset(leftEye.x - lensW * 0.62f, leftEye.y - lensH * 0.55f),
                    size = Size(eyeDist + lensW * 1.24f, lensH * 1.1f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(lensH * 0.5f)
                )
            } else {
                listOf(leftEye, rightEye).forEach { eye ->
                    if (params.variant == 5) {
                        // Rimless: outline only.
                        drawOval(
                            color = accent.copy(alpha = 0.9f * a),
                            topLeft = Offset(eye.x - lensW / 2f, eye.y - lensH / 2f),
                            size = Size(lensW, lensH),
                            style = Stroke(width = 3f)
                        )
                    } else if (params.variant == 1) {
                        drawCircle(dark, radius = lensH * 0.62f, center = eye)
                        drawCircle(tint, radius = lensH * 0.62f, center = eye)
                    } else {
                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(tint, dark)),
                            topLeft = Offset(eye.x - lensW / 2f, eye.y - lensH / 2f),
                            size = Size(lensW, lensH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                                if (params.variant == 2) lensH * 0.18f else lensH * 0.45f
                            )
                        )
                    }
                    // Shine streak.
                    drawLine(
                        Color.White.copy(alpha = 0.5f * a),
                        Offset(eye.x - lensW * 0.28f, eye.y + lensH * 0.3f),
                        Offset(eye.x + lensW * 0.05f, eye.y - lensH * 0.32f),
                        strokeWidth = 4f
                    )
                }
                // Bridge.
                drawLine(
                    dark,
                    Offset(leftEye.x + lensW * 0.42f, leftEye.y - lensH * 0.18f),
                    Offset(rightEye.x - lensW * 0.42f, rightEye.y - lensH * 0.18f),
                    strokeWidth = eyeDist * 0.07f
                )
            }
            // Soft accent grade so the look reads as one filter.
            drawRect(accent.copy(alpha = 0.07f * a), size = Size(w, h), blendMode = BlendMode.Screen)
        }
        AiArRenderMode.BEAUTY -> {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = glowA * 0.55f),
                        Color.White.copy(alpha = glowA * 0.28f),
                        Color.Transparent
                    ),
                    center = faceCenter,
                    radius = faceRadiusY * 1.25f
                ),
                topLeft = Offset(faceCenter.x - faceRadiusX * 1.25f, faceCenter.y - faceRadiusY * 1.25f),
                size = Size(faceRadiusX * 2.5f, faceRadiusY * 2.5f),
                blendMode = BlendMode.Screen
            )
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.55f to Color.Transparent,
                        1f to accent.copy(alpha = 0.22f * a)
                    ),
                    center = faceCenter,
                    radius = w * 0.65f
                ),
                size = Size(w, h),
                blendMode = BlendMode.Multiply
            )
        }
        AiArRenderMode.BIG_EYES, AiArRenderMode.FACE_EYES -> {
            val ringR = eyeDist * (if (params.mode == AiArRenderMode.BIG_EYES) 0.30f else 0.24f) * (1f + params.variant.toFloat() * 0.045f)
            listOf(leftEye, rightEye).forEach { eye ->
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.35f * a),
                            accent.copy(alpha = 0.30f * a),
                            Color.Transparent
                        ),
                        center = eye,
                        radius = ringR * 1.5f
                    ),
                    radius = ringR * 1.5f,
                    center = eye,
                    blendMode = BlendMode.Screen
                )
                drawCircle(
                    color = accent.copy(alpha = 0.9f * a),
                    radius = ringR,
                    center = eye,
                    style = Stroke(width = 3.5f)
                )
                drawSparkleStar(
                    center = Offset(eye.x + ringR * 0.7f, eye.y - ringR * 0.7f),
                    size = ringR * 0.45f,
                    intensity = a
                )
            }
            if (params.mode == AiArRenderMode.FACE_EYES) {
                // Under-eye glow.
                listOf(leftEye, rightEye).forEach { eye ->
                    drawOval(
                        color = accent.copy(alpha = 0.28f * a),
                        topLeft = Offset(eye.x - ringR, eye.y + ringR * 0.55f),
                        size = Size(ringR * 2f, ringR * 0.7f),
                        blendMode = BlendMode.Screen
                    )
                }
            }
        }
        AiArRenderMode.FESTIVAL -> {
            // Garland of dots across the top.
            val dots = 10 + params.variant
            for (i in 0 until dots) {
                val x = w * (i + 0.5f) / dots
                val y = h * 0.045f + kotlin.math.sin(i * 0.9f + ticker * 6.28f) * h * 0.008f
                drawCircle(
                    color = if (i % 2 == 0) accent.copy(alpha = 0.95f * a)
                    else Color(0xFFFFD54F).copy(alpha = 0.95f * a),
                    radius = w * (0.012f + params.variant.toFloat() * 0.0016f),
                    center = Offset(x, y)
                )
            }
            // Diya glows in the bottom corners, flickering.
            val flick = 0.8f + 0.2f * kotlin.math.sin(ticker * 6.28f * 3f)
            listOf(Offset(w * 0.09f, h * 0.93f), Offset(w * 0.91f, h * 0.93f)).forEach { c ->
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFB74D).copy(alpha = 0.75f * a * flick),
                            accent.copy(alpha = 0.30f * a),
                            Color.Transparent
                        ),
                        center = c,
                        radius = w * 0.22f
                    ),
                    radius = w * 0.22f,
                    center = c,
                    blendMode = BlendMode.Screen
                )
            }
            // Frame glow.
            drawRect(
                color = accent.copy(alpha = (if (params.variant == 0) 0.75f else 0.45f) * a),
                style = Stroke(width = 5f)
            )
            drawRect(accent.copy(alpha = 0.08f * a), size = Size(w, h), blendMode = BlendMode.Screen)
        }
        AiArRenderMode.MASKS -> {
            // Mesh grid inside the face ellipse + accent tint.
            drawOval(
                color = accent.copy(alpha = 0.20f * a),
                topLeft = Offset(faceCenter.x - faceRadiusX, faceCenter.y - faceRadiusY),
                size = Size(faceRadiusX * 2f, faceRadiusY * 2f),
                blendMode = BlendMode.Screen
            )
            val step = faceRadiusX / 4f
            var gx = faceCenter.x - faceRadiusX
            while (gx <= faceCenter.x + faceRadiusX) {
                drawLine(
                    accent.copy(alpha = 0.45f * a),
                    Offset(gx, faceCenter.y - faceRadiusY),
                    Offset(gx, faceCenter.y + faceRadiusY),
                    strokeWidth = 1.6f
                )
                gx += step
            }
            var gy = faceCenter.y - faceRadiusY
            while (gy <= faceCenter.y + faceRadiusY) {
                drawLine(
                    accent.copy(alpha = 0.45f * a),
                    Offset(faceCenter.x - faceRadiusX, gy),
                    Offset(faceCenter.x + faceRadiusX, gy),
                    strokeWidth = 1.6f
                )
                gy += step
            }
            drawOval(
                color = accent.copy(alpha = 0.8f * a),
                topLeft = Offset(faceCenter.x - faceRadiusX, faceCenter.y - faceRadiusY),
                size = Size(faceRadiusX * 2f, faceRadiusY * 2f),
                style = Stroke(width = 3f)
            )
        }
        AiArRenderMode.HAIR_MAKEUP -> {
            // Blush on both cheeks.
            listOf(-1f, 1f).forEach { side ->
                val cheek = Offset(
                    faceCenter.x + side * faceRadiusX * 0.55f,
                    faceCenter.y + faceRadiusY * 0.28f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = (if (params.variant == 1) 0.65f else 0.38f) * a),
                            Color.Transparent
                        ),
                        center = cheek,
                        radius = faceRadiusX * 0.42f
                    ),
                    radius = faceRadiusX * 0.42f,
                    center = cheek,
                    blendMode = BlendMode.Screen
                )
            }
            // Lip tint (mouth sits in the lower third of the face bounds).
            val mouth = Offset(faceCenter.x, faceCenter.y + faceRadiusY * 0.62f)
            drawOval(
                color = accent.copy(alpha = (if (params.variant == 0) 0.75f else 0.45f) * a),
                topLeft = Offset(mouth.x - faceRadiusX * 0.30f, mouth.y - faceRadiusY * 0.09f),
                size = Size(faceRadiusX * 0.60f, faceRadiusY * 0.18f),
                blendMode = BlendMode.Multiply
            )
            // Hair tint band above the face.
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = 0.35f * a), Color.Transparent),
                    startY = (faceCenter.y - faceRadiusY * 1.5f).coerceAtLeast(0f),
                    endY = faceCenter.y - faceRadiusY * 0.55f
                ),
                topLeft = Offset(0f, (faceCenter.y - faceRadiusY * 1.5f).coerceAtLeast(0f)),
                size = Size(w, faceRadiusY * 0.95f),
                blendMode = BlendMode.Screen
            )
        }
        AiArRenderMode.DEPTH -> {
            val ringR = faceRadiusX * (1.08f + params.variant.toFloat() * 0.07f + 0.08f * kotlin.math.sin(ticker * 6.28f))
            drawCircle(
                color = accent.copy(alpha = 0.85f * a),
                radius = ringR,
                center = faceCenter,
                style = Stroke(width = 4f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.5f * a),
                radius = ringR * 1.18f,
                center = faceCenter,
                style = Stroke(width = 2f)
            )
            // Bokeh dots.
            for (i in 0 until 12) {
                val fx = ((i * 37) % 100) / 100f
                val fy = ((i * 53 + 17) % 100) / 100f
                drawCircle(
                    color = accent.copy(alpha = 0.30f * a),
                    radius = w * (0.02f + (i % 3) * 0.012f),
                    center = Offset(w * fx, h * fy),
                    blendMode = BlendMode.Screen
                )
            }
        }
        AiArRenderMode.DISTORTION -> {
            // Concentric warp rings around the face (export warps pixels).
            for (i in 1..4) {
                val r = faceRadiusX * (0.45f + i * 0.32f) *
                    (1f + 0.05f * kotlin.math.sin(ticker * 6.28f + i))
                drawCircle(
                    color = accent.copy(alpha = (0.65f - i * 0.11f) * a),
                    radius = r,
                    center = faceCenter,
                    style = Stroke(width = 3.5f)
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.25f * a), Color.Transparent),
                    center = faceCenter,
                    radius = faceRadiusX * 1.4f
                ),
                radius = faceRadiusX * 1.4f,
                center = faceCenter,
                blendMode = BlendMode.Screen
            )
        }
        AiArRenderMode.OVERLAY, AiArRenderMode.MOTION -> {
            if (params.mode == AiArRenderMode.MOTION) {
                val pulse = 0.5f + 0.5f * kotlin.math.sin(ticker * 6.28f * 2f)
                drawCircle(
                    color = accent.copy(alpha = (0.35f + 0.5f * pulse) * a),
                    radius = faceRadiusX * (1.15f + 0.25f * pulse),
                    center = faceCenter,
                    style = Stroke(width = 5f)
                )
            }
            // Falling particles; shape follows the variant.
            for (i in 0 until 22) {
                val seedX = ((i * 41 + 13) % 100) / 100f
                val speed = 0.10f + (i % 5) * 0.035f
                val fy = (seedX + ticker * speed * 4f) % 1f
                val cx = w * seedX + kotlin.math.sin(ticker * 6.28f + i) * w * 0.012f
                val cy = h * fy
                val r = w * (0.012f + (i % 3) * 0.008f)
                val col = if (i % 3 == 0) Color.White.copy(alpha = 0.9f * a)
                else accent.copy(alpha = 0.9f * a)
                when (params.variant) {
                    1 -> drawCircle(col, radius = r, center = Offset(cx, cy), style = Stroke(width = 2.5f))
                    2 -> drawSparkleStar(center = Offset(cx, cy), size = r * 1.7f, intensity = a)
                    3 -> drawRect(
                        col,
                        topLeft = Offset(cx - r, cy - r * 0.5f),
                        size = Size(r * 2f, r)
                    )
                    else -> drawCircle(col, radius = r, center = Offset(cx, cy))
                }
            }
        }
    }
    // Spec blend approximation, mirroring the export shader post-pass.
    when (blend) {
        com.apexstudio.app.data.ar.ArBlend.ADD ->
            drawRect(accent.copy(alpha = 0.14f * a), size = Size(w, h), blendMode = BlendMode.Plus)
        com.apexstudio.app.data.ar.ArBlend.SCREEN ->
            drawRect(accent.copy(alpha = 0.12f * a), size = Size(w, h), blendMode = BlendMode.Screen)
        com.apexstudio.app.data.ar.ArBlend.MULTIPLY ->
            drawRect(accent.copy(alpha = 0.16f * a), size = Size(w, h), blendMode = BlendMode.Multiply)
        com.apexstudio.app.data.ar.ArBlend.NORMAL -> Unit
    }
}
