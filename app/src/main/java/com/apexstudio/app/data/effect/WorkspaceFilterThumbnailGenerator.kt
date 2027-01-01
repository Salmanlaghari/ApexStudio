package com.apexstudio.app.data.effect

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.apexstudio.app.R
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.domain.model.WorkspaceFilterPresetAdditions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.pow

/**
 * Small photographic thumbnails for the workspace filter and visual-effect pickers. The pixel
 * math mirrors the shared GLSL look/effect branches at fixed representative animation times, so
 * cards show the selected look instead of only its catalog swatch. The active video preview still
 * uses the authoritative GLSL renderer.
 */
internal object WorkspaceFilterThumbnailGenerator {
    private const val SIZE = 88

    suspend fun generate(
        context: Context,
        source: Bitmap?,
        presetIds: List<String>,
        strength: Float = 0.82f,
    ): Map<String, ImageBitmap> = withContext(Dispatchers.Default) {
        val base = source?.let(::centerCrop) ?: bundledSample(context)
        val result = presetIds.distinct().associateWith { id ->
            try {
            val shader = com.apexstudio.app.data.drive.DownloadedShaderStore.find(id)
            if (shader != null) {
                com.apexstudio.app.data.drive.ShaderThumbnailRenderer.render(
                    shaderSource = shader.source,
                    sample = base,
                    settings = com.apexstudio.app.data.drive.ShaderSettingsStore.get(id)
                        .copy(strength = strength),
                    animated = shader.isAnimated,
                )?.asImageBitmap() ?: base.copy(base.config ?: Bitmap.Config.ARGB_8888, false).asImageBitmap()
            } else {
                applyPreset(base, id, strength).asImageBitmap()
            }
            } catch (_: Exception) {
                base.copy(base.config ?: Bitmap.Config.ARGB_8888, false).asImageBitmap()
            }
        }
        if (base !== source && !base.isRecycled) base.recycle()
        result
    }

    /** Real GL thumbnail for one downloaded shader entry (filters and effects). */
    suspend fun generateShaderThumbnails(
        context: Context,
        ids: List<String>,
    ): Map<String, ImageBitmap> = withContext(Dispatchers.Default) {
        val base = centerCrop(bundledSample(context))
        val result = ids.distinct().mapNotNull { id ->
            val shader = com.apexstudio.app.data.drive.DownloadedShaderStore.find(id) ?: return@mapNotNull null
            com.apexstudio.app.data.drive.ShaderThumbnailRenderer.render(
                shaderSource = shader.source,
                sample = base,
                settings = com.apexstudio.app.data.drive.ShaderSettingsStore.get(id),
                animated = shader.isAnimated,
            )?.let { id to it.asImageBitmap() }
        }.toMap()
        if (!base.isRecycled) base.recycle()
        result
    }

    /** Deterministic, testable CPU mirror of the shared GLSL color-look branches. */
    internal fun applyPreset(source: Bitmap, id: String, strength: Float = 0.82f): Bitmap {
        val downloaded = DownloadedWorkspaceFilters.find(id)
        require(id in WorkspaceEffectPresets.all || downloaded != null) {
            "Unsupported workspace effect preview: $id"
        }
        // Downloaded GLSL shaders render through ShaderThumbnailRenderer (real GL).
        if (downloaded?.shaderSource != null) return source
        if (id !in WorkspaceEffectPresets.filterIds && downloaded == null) {
            return applyShaderEffect(source, id, strength)
        }
        val width = source.width.coerceAtLeast(1)
        val height = source.height.coerceAtLeast(1)
        val input = IntArray(width * height)
        val output = IntArray(input.size)
        source.getPixels(input, 0, width, 0, 0, width, height)
        val blend = strength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        val addition = WorkspaceFilterPresetAdditions.find(id)?.parameters
            ?: downloaded?.parameters
        for (index in input.indices) {
            val pixel = input[index]
            val r = Color.red(pixel) / 255f
            val g = Color.green(pixel) / 255f
            val b = Color.blue(pixel) / 255f
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            val graded = if (id == "filter_lakha_4k_hdr") {
                val x = index % width
                val y = index / width
                fun rgbAt(px: Int, py: Int): FloatArray {
                    val neighbor = input[py.coerceIn(0, height - 1) * width + px.coerceIn(0, width - 1)]
                    return floatArrayOf(Color.red(neighbor) / 255f, Color.green(neighbor) / 255f, Color.blue(neighbor) / 255f)
                }
                val left = rgbAt(x - 1, y)
                val right = rgbAt(x + 1, y)
                val up = rgbAt(x, y - 1)
                val down = rgbAt(x, y + 1)
                val blur = FloatArray(3) { channel -> (left[channel] + right[channel] + up[channel] + down[channel]) * 0.25f }
                val params = addition ?: error("Lakha HDR parameters are not registered")
                val detail = FloatArray(3) { channel -> floatArrayOf(r, g, b)[channel] - blur[channel] }
                val hdr = FloatArray(3) { channel -> (floatArrayOf(r, g, b)[channel] + detail[channel] * (params.gainR * 1.4f + params.gainG * 0.6f)).coerceIn(0f, 1f) }
                val hdrLuma = luma(hdr)
                val lift = (1f - smoothstep(0f, 0.55f, hdrLuma)) * params.gainB * 0.22f
                val recovered = smoothstep(0.65f, 1f, hdrLuma) * params.gainB * 0.08f
                val curve = FloatArray(3) { channel ->
                    val lifted = (hdr[channel] + lift - recovered).coerceIn(0f, 1f)
                    lifted * lifted * (3f - 2f * lifted)
                }
                val curveMix = 0.28f + params.gainG * 0.18f
                val blended = FloatArray(3) { channel -> hdr[channel] + (curve[channel] - hdr[channel]) * curveMix }
                val maxChannel = maxOf(blended[0], blended[1], blended[2])
                val minChannel = minOf(blended[0], blended[1], blended[2])
                val chroma = maxChannel - minChannel
                var hue = 0f
                if (chroma > 0.00001f) {
                    hue = when {
                        maxChannel == blended[0] -> (blended[1] - blended[2]) / chroma +
                            if (blended[1] < blended[2]) 6f else 0f
                        maxChannel == blended[1] -> (blended[2] - blended[0]) / chroma + 2f
                        else -> (blended[0] - blended[1]) / chroma + 4f
                    } / 6f
                }
                val skyMask = smoothstep(0.20f, 0.30f, hue) * (1f - smoothstep(0.70f, 0.80f, hue))
                val saturation = 1.15f + skyMask * (params.offsetR * 0.85f - 0.15f)
                val blendedLuma = luma(blended)
                FloatArray(3) { channel -> blendedLuma + (blended[channel] - blendedLuma) * saturation }
            } else addition?.let { params ->
                var pr = luma + (r - luma) * params.saturation
                var pg = luma + (g - luma) * params.saturation
                var pb = luma + (b - luma) * params.saturation
                pr = (pr - 0.5f) * params.contrast + 0.5f
                pg = (pg - 0.5f) * params.contrast + 0.5f
                pb = (pb - 0.5f) * params.contrast + 0.5f
                floatArrayOf(
                    max0(pr * params.gainR + params.offsetR).pow(1f / params.gamma.coerceAtLeast(0.05f)),
                    max0(pg * params.gainG + params.offsetG).pow(1f / params.gamma.coerceAtLeast(0.05f)),
                    max0(pb * params.gainB + params.offsetB).pow(1f / params.gamma.coerceAtLeast(0.05f)),
                )
            } ?: basePreset(id, r, g, b, luma)
            output[index] = color(pixel, r, g, b, graded, blend)
        }
        return Bitmap.createBitmap(output, width, height, Bitmap.Config.ARGB_8888)
    }

    /** Bundled photographic sample used by the Drive catalog cards. */
    internal suspend fun sampleForPreview(context: Context): Bitmap = withContext(Dispatchers.Default) {
        bundledSample(context)
    }

    /** Real sample look for a Drive manifest preview, before its file is downloaded. */
    internal suspend fun generateSinglePreview(
        context: Context,
        parameters: WorkspaceFilterPresetAdditions.Parameters,
    ): Bitmap = withContext(Dispatchers.Default) {
        val base = centerCrop(bundledSample(context))
        val filtered = applyParameters(base, parameters, 0.82f)
        if (!base.isRecycled) base.recycle()
        filtered
    }

    /** Shared CPU grade math: saturation > contrast > gain/offset > gamma > strength blend. */
    private fun applyParameters(
        source: Bitmap,
        params: WorkspaceFilterPresetAdditions.Parameters,
        strength: Float,
    ): Bitmap {
        val width = source.width.coerceAtLeast(1)
        val height = source.height.coerceAtLeast(1)
        val input = IntArray(width * height)
        val output = IntArray(input.size)
        source.getPixels(input, 0, width, 0, 0, width, height)
        val blend = strength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        for (index in input.indices) {
            val pixel = input[index]
            val r = Color.red(pixel) / 255f
            val g = Color.green(pixel) / 255f
            val b = Color.blue(pixel) / 255f
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            var pr = luma + (r - luma) * params.saturation
            var pg = luma + (g - luma) * params.saturation
            var pb = luma + (b - luma) * params.saturation
            pr = (pr - 0.5f) * params.contrast + 0.5f
            pg = (pg - 0.5f) * params.contrast + 0.5f
            pb = (pb - 0.5f) * params.contrast + 0.5f
            val graded = floatArrayOf(
                max0(pr * params.gainR + params.offsetR).pow(1f / params.gamma.coerceAtLeast(0.05f)),
                max0(pg * params.gainG + params.offsetG).pow(1f / params.gamma.coerceAtLeast(0.05f)),
                max0(pb * params.gainB + params.offsetB).pow(1f / params.gamma.coerceAtLeast(0.05f)),
            )
            output[index] = color(pixel, r, g, b, graded, blend)
        }
        return Bitmap.createBitmap(output, width, height, Bitmap.Config.ARGB_8888)
    }

    /** CPU mirror of non-filter branches in the shared GLSL; animated samples use fixed times. */
    private fun applyShaderEffect(source: Bitmap, id: String, strength: Float): Bitmap {
        val width = source.width.coerceAtLeast(1)
        val height = source.height.coerceAtLeast(1)
        val input = IntArray(width * height)
        val output = IntArray(input.size)
        source.getPixels(input, 0, width, 0, 0, width, height)
        val intensity = strength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        val kind = when (id) {
            WorkspaceEffectPresets.MONO -> 0
            WorkspaceEffectPresets.WARM -> 1
            WorkspaceEffectPresets.PIXELATE -> 2
            WorkspaceEffectPresets.SPLIT_2 -> 3
            WorkspaceEffectPresets.SPLIT_3 -> 4
            WorkspaceEffectPresets.CARTOON -> 5
            WorkspaceEffectPresets.BUBBLE -> 6
            WorkspaceEffectPresets.HEARTS -> 7
            WorkspaceEffectPresets.HEARTBEAT -> 8
            WorkspaceEffectPresets.ICE -> 9
            WorkspaceEffectPresets.VFX_CHROMATIC_SPLIT -> 23
            WorkspaceEffectPresets.VFX_SCAN_GLITCH -> 24
            WorkspaceEffectPresets.VFX_LIGHT_LEAK -> 25
            WorkspaceEffectPresets.VFX_VIGNETTE -> 26
            WorkspaceEffectPresets.VFX_EDGE_GLOW -> 27
            WorkspaceEffectPresets.NEON_GLOW -> 29
            WorkspaceEffectPresets.CINEMATIC_FILM -> 30
            WorkspaceEffectPresets.SOFT_BOKEH -> 31
            WorkspaceEffectPresets.CYBERPUNK_GLOW -> 32
            WorkspaceEffectPresets.SMOKE_FOG -> 33
            WorkspaceEffectPresets.PORTRAIT_ENHANCE -> 34
            WorkspaceEffectPresets.BACKGROUND_BLUR -> 35
            WorkspaceEffectPresets.DRAMATIC_LIGHTING -> 36
            WorkspaceEffectPresets.DASH_MAGNIFIER -> 42
            WorkspaceEffectPresets.FX_1994 -> 43
            WorkspaceEffectPresets.FX_3D_GLASSES -> 44
            WorkspaceEffectPresets.FX_ACID_BLOTTER -> 45
            WorkspaceEffectPresets.FX_APP_WINDOW -> 46
            WorkspaceEffectPresets.FX_AURA -> 47
            WorkspaceEffectPresets.FX_BLURRED -> 48
            WorkspaceEffectPresets.FX_CAMERA_SHAKE -> 49
            else -> error("Unsupported shader effect preview: $id")
        }
        val aspect = width.toFloat() / height.toFloat()
        val elapsedSeconds = when (kind) {
            6 -> 0.6f  // show moving bubbles away from their initial coincidence
            7 -> 0.4f  // keep the hearts visibly floating
            8 -> 0.09f // sample at the first heartbeat peak, not its near-zero phase
            24 -> SCAN_GLITCH_SAMPLE_TIME_SECONDS
            42 -> 0.7f // dash lens mid-wobble, dashes clearly separated
            43, 45, 48 -> 0.41f
            49 -> 0.7f
            else -> 0f
        }

        fun pixel(x: Int, y: Int): FloatArray {
            val packed = input[y.coerceIn(0, height - 1) * width + x.coerceIn(0, width - 1)]
            return floatArrayOf(
                Color.red(packed) / 255f,
                Color.green(packed) / 255f,
                Color.blue(packed) / 255f
            )
        }

        /** GLSL v=0 is the bottom row; Android bitmaps store their top row first. */
        fun sampleUv(u: Float, v: Float): FloatArray {
            val x = u.coerceIn(0f, 1f) * width - 0.5f
            val y = (1f - v.coerceIn(0f, 1f)) * height - 0.5f
            val x0 = floor(x).toInt()
            val y0 = floor(y).toInt()
            val fx = x - x0
            val fy = y - y0
            val topLeft = pixel(x0, y0)
            val topRight = pixel(x0 + 1, y0)
            val bottomLeft = pixel(x0, y0 + 1)
            val bottomRight = pixel(x0 + 1, y0 + 1)
            return FloatArray(3) { channel ->
                val top = mixScalar(topLeft[channel], topRight[channel], fx)
                val bottom = mixScalar(bottomLeft[channel], bottomRight[channel], fx)
                mixScalar(top, bottom, fy)
            }
        }

        fun grayOf(c: FloatArray) = luma(c).let { floatArrayOf(it, it, it) }
        fun mul(c: FloatArray, r: Float, g: Float, b: Float) =
            floatArrayOf(c[0] * r, c[1] * g, c[2] * b)
        fun scale(c: FloatArray, s: Float) = floatArrayOf(c[0] * s, c[1] * s, c[2] * s)
        fun addScalar(c: FloatArray, amount: Float) =
            floatArrayOf(c[0] + amount, c[1] + amount, c[2] + amount)

        /** CPU mirror of the GLSL studioBlur 9-tap kernel at [radiusPx]. */
        fun studioBlurAt(u: Float, v: Float, radiusPx: Float): FloatArray {
            val rx = radiusPx / width
            val ry = radiusPx / height
            val sum = FloatArray(3)
            fun tap(du: Float, dv: Float, weight: Float) {
                val sample = sampleUv(u + du, v + dv)
                sum[0] += sample[0] * weight
                sum[1] += sample[1] * weight
                sum[2] += sample[2] * weight
            }
            tap(0f, 0f, 0.227027f)
            tap(rx, 0f, 0.194595f)
            tap(-rx, 0f, 0.194595f)
            tap(0f, ry, 0.121313f)
            tap(0f, -ry, 0.121313f)
            tap(rx, ry, 0.065116f)
            tap(-rx, -ry, 0.065116f)
            tap(rx, -ry, 0.065116f)
            tap(-rx, ry, 0.065116f)
            return sum
        }

        /** CPU mirror of the GLSL studioEdgeGlow at 2px neighbour taps. */
        fun studioEdgeGlowAt(
            u: Float,
            v: Float,
            base: FloatArray,
            glow: FloatArray,
            strength: Float
        ): FloatArray {
            val rx = 2f / width
            val ry = 2f / height
            val baseLuma = luma(base)
            val edge = kotlin.math.abs(luma(sampleUv(u + rx, v)) - baseLuma) +
                kotlin.math.abs(luma(sampleUv(u - rx, v)) - baseLuma) +
                kotlin.math.abs(luma(sampleUv(u, v + ry)) - baseLuma) +
                kotlin.math.abs(luma(sampleUv(u, v - ry)) - baseLuma)
            return add(base, glow, smoothstep(0.03f, 0.45f, edge) * strength)
        }

        fun studioGrainAt(u: Float, v: Float, amount: Float): Float =
            (hash21(u * 1920f, v * 1080f + fract(elapsedSeconds)) - 0.5f) * amount

        for (y in 0 until height) {
            for (x in 0 until width) {
                val original = pixel(x, y)
                val u = (x + 0.5f) / width
                val v = 1f - (y + 0.5f) / height
                var effected = original
                when (kind) {
                    0 -> luma(original).let { effected = floatArrayOf(it, it, it) }
                    1 -> effected = floatArrayOf(original[0] * 1.08f, original[1], original[2] * 0.86f)
                    2 -> {
                        val blockPx = 32f + (6f - 32f) * intensity
                        val sampleX = floor(u * width / blockPx) * blockPx + blockPx * 0.5f
                        val sampleY = floor(v * height / blockPx) * blockPx + blockPx * 0.5f
                        effected = sampleUv(sampleX / width, sampleY / height)
                    }
                    3, 4 -> {
                        val count = if (kind == 3) 2f else 3f
                        effected = sampleUv(fract(u * count), v)
                    }
                    5 -> {
                        val north = sampleUv(u, v + 2f / height)
                        val east = sampleUv(u + 2f / width, v)
                        val edge = maxOf(distance(original, north), distance(original, east))
                        val ink = smoothstep(0.12f, 0.38f, edge)
                        val steps = 9f + (4f - 9f) * intensity
                        val poster = original.map { floor(it * steps + 0.5f) / steps }.toFloatArray()
                        val inkColor = floatArrayOf(0.22f, 0.25f, 0.31f)
                        effected = FloatArray(3) { channel ->
                            poster[channel] * mixScalar(1f, inkColor[channel], ink * 0.8f)
                        }
                    }
                    6 -> {
                        var warpedU = u
                        var warpedV = v
                        var rim = 0f
                        var shine = 0f
                        for (index in 0..2) {
                            val centerX = when (index) {
                                0 -> 0.27f + 0.035f * kotlin.math.sin(elapsedSeconds * 0.65f)
                                1 -> 0.69f + 0.03f * kotlin.math.cos(elapsedSeconds * 0.5f + 1f)
                                else -> 0.48f + 0.04f * kotlin.math.sin(elapsedSeconds * 0.4f + 2f)
                            }
                            val centerY = when (index) {
                                0 -> 0.34f + 0.025f * kotlin.math.cos(elapsedSeconds * 0.8f)
                                1 -> 0.62f + 0.035f * kotlin.math.sin(elapsedSeconds * 0.7f)
                                else -> 0.22f + 0.025f * kotlin.math.cos(elapsedSeconds * 0.6f)
                            }
                            val dx = (u - centerX) * aspect
                            val dy = v - centerY
                            val radius = if (index == 1) 0.145f else 0.105f
                            val distanceToCenter = kotlin.math.sqrt(dx * dx + dy * dy)
                            val inside = 1f - smoothstep(radius - 0.012f, radius + 0.012f, distanceToCenter)
                            val edge = 1f - smoothstep(0.014f, 0.033f, kotlin.math.abs(distanceToCenter - radius))
                            warpedU += (centerX - u) * (inside * 0.18f)
                            warpedV += (centerY - v) * (inside * 0.18f)
                            rim = maxOf(rim, edge)
                            val glintX = dx + radius * 0.36f
                            val glintY = dy - radius * 0.48f
                            val glint = 1f - smoothstep(0.018f, 0.045f, kotlin.math.sqrt(glintX * glintX + glintY * glintY))
                            shine = maxOf(shine, glint * inside)
                        }
                        val refracted = sampleUv(warpedU, warpedV)
                        effected = add(
                            mix(refracted, floatArrayOf(0.72f, 0.91f, 1f), rim * 0.58f),
                            floatArrayOf(0.18f, 0.28f, 0.34f),
                            shine
                        )
                    }
                    7 -> {
                        val bob = kotlin.math.sin(elapsedSeconds * 2f) * 0.035f
                        effected = addHeart(original, u, v, 0.22f, 0.28f + bob, 0.095f, floatArrayOf(1f, 0.25f, 0.40f))
                        effected = addHeart(effected, u, v, 0.53f, 0.66f - bob, 0.078f, floatArrayOf(1f, 0.48f, 0.66f))
                        effected = addHeart(effected, u, v, 0.79f, 0.39f + bob, 0.088f, floatArrayOf(0.98f, 0.31f, 0.52f))
                    }
                    8 -> {
                        val phase = fract(elapsedSeconds * 1.15f)
                        val first = (phase - 0.09f) * 27f
                        val second = (phase - 0.24f) * 25f
                        val beat = maxOf(kotlin.math.exp(-first * first), 0.72f * kotlin.math.exp(-second * second))
                        effected = floatArrayOf(
                            original[0] * (1f + 0.14f * beat) + 0.10f * beat,
                            original[1] * (1f - 0.16f * beat) + 0.008f * beat,
                            original[2] * (1f - 0.10f * beat) + 0.018f * beat
                        )
                    }
                    9 -> {
                        val cellX = floor(u * 54f)
                        val cellY = floor(v * 54f)
                        val frost = if (hash21(cellX, cellY) >= 0.994f) 1f else 0f
                        val radius = kotlin.math.sqrt(((u - 0.5f) * aspect) * ((u - 0.5f) * aspect) + (v - 0.5f) * (v - 0.5f))
                        val vignette = smoothstep(0f, 0.7f, radius)
                        effected = floatArrayOf(
                            original[0] * 0.78f + 0.05f * vignette + 0.75f * frost * 0.45f,
                            original[1] * 0.93f + 0.12f * vignette + 0.91f * frost * 0.45f,
                            original[2] * 1.17f + 0.18f * vignette + frost * 0.45f
                        )
                    }
                    23 -> {
                        val shiftU = (2f + 5f * intensity) / width
                        effected = floatArrayOf(sampleUv(u + shiftU, v)[0], original[1], sampleUv(u - shiftU, v)[2])
                    }
                    24 -> {
                        val band = if (fract(v * 18f + elapsedSeconds * 2.7f) >= 0.70f) 1f else 0f
                        val row = floor(v * 32f)
                        val burst = if (hash21(floor(elapsedSeconds * 7f), row) >= 0.72f) 1f else 0f
                        val active = band * burst * intensity
                        val displacement = (hash21(elapsedSeconds, row) - 0.5f) * 0.10f * active
                        val displacedU = (u + displacement).coerceIn(0f, 1f)
                        effected = sampleUv(displacedU, v)
                        val shiftedRed = sampleUv(displacedU + 2f / width, v)[0]
                        effected[0] = mixScalar(effected[0], shiftedRed, active * 0.7f)
                    }
                    25 -> {
                        val sweep = 0.5f + 0.5f * kotlin.math.sin(elapsedSeconds * 0.42f + u * 3.2f - v * 1.8f)
                        val distance = kotlin.math.sqrt((u - 0.08f) * (u - 0.08f) + (v - 0.82f) * (v - 0.82f))
                        val leak = smoothstep(0.25f, 0.95f, sweep) * (1f - smoothstep(0.15f, 0.75f, distance))
                        effected = add(original, floatArrayOf(1f, 0.42f, 0.12f), leak * 0.78f)
                    }
                    26 -> {
                        val radius = kotlin.math.sqrt(((u - 0.5f) * aspect) * ((u - 0.5f) * aspect) + (v - 0.5f) * (v - 0.5f))
                        val shade = 1f - smoothstep(0.22f, 0.82f, radius)
                        effected = FloatArray(3) { original[it] * mixScalar(0.35f, 1f, shade) }
                    }
                    27 -> {
                        val north = sampleUv(u, v + 1f / height)
                        val east = sampleUv(u + 1f / width, v)
                        val south = sampleUv(u, v - 1f / height)
                        val west = sampleUv(u - 1f / width, v)
                        val edge = (distance(original, north) + distance(original, east) + distance(original, south) + distance(original, west)) * 1.8f
                        val glow = smoothstep(0.10f, 0.65f, edge) * 0.9f
                        effected = add(original, floatArrayOf(0.22f, 0.62f, 1f), glow)
                    }
                    29 -> {
                        // Neon Glow: saturated grade, cyan/violet edge glow, bloom.
                        var c = mul(original, 1.06f, 1.02f, 1.10f)
                        c = mix(grayOf(c), c, 1.45f)
                        c = studioEdgeGlowAt(u, v, c, floatArrayOf(0.15f, 0.85f, 1f), 0.55f)
                        c = studioEdgeGlowAt(u, v, c, floatArrayOf(0.65f, 0.25f, 1f), 0.30f)
                        effected = add(
                            c, studioBlurAt(u, v, 10f),
                            smoothstep(0.55f, 1.1f, luma(original)) * 0.65f
                        )
                    }
                    30 -> {
                        // Cinematic Film: teal shadows, orange highlights, grain, vignette.
                        val l = luma(original)
                        var c = mix(
                            mul(original, 0.82f, 0.98f, 1.05f),
                            mul(original, 1.10f, 0.96f, 0.78f),
                            smoothstep(0.15f, 0.85f, l)
                        )
                        c = FloatArray(3) { (c[it] - 0.5f) * 1.12f + 0.5f }
                        c = addScalar(c, studioGrainAt(u, v, 0.10f))
                        val dx = u - 0.5f
                        val dy = v - 0.5f
                        effected = scale(c, 1f - (dx * dx + dy * dy) * 0.85f)
                    }
                    31 -> {
                        // Soft Bokeh: blur grows with brightness, highlights bloom softly.
                        val l = luma(original)
                        var c = mix(
                            original, studioBlurAt(u, v, 9f),
                            0.25f + 0.55f * smoothstep(0.45f, 1f, l)
                        )
                        c = add(
                            c, studioBlurAt(u, v, 14f),
                            smoothstep(0.65f, 1.2f, l) * 0.55f
                        )
                        effected = c
                    }
                    32 -> {
                        // Cyberpunk Glow: magenta shadows, cyan highlights, neon edges.
                        val l = luma(original)
                        var c = mix(
                            mul(original, 1.12f, 0.78f, 1.05f),
                            mul(original, 0.78f, 1.02f, 1.12f),
                            smoothstep(0.2f, 0.8f, l)
                        )
                        c = mix(grayOf(c), c, 1.35f)
                        c = studioEdgeGlowAt(u, v, c, floatArrayOf(1f, 0.20f, 0.85f), 0.35f)
                        c = studioEdgeGlowAt(u, v, c, floatArrayOf(0.10f, 0.90f, 1f), 0.35f)
                        effected = c
                    }
                    33 -> {
                        // Smoke & Fog: animated layered fog, thicker near frame bottom.
                        val t = elapsedSeconds * 0.08f
                        var fog = 0.5f + 0.5f * kotlin.math.sin(
                            u * 5f + t + kotlin.math.sin(v * 3f - t * 0.7f)
                        )
                        fog *= 0.6f + 0.4f * kotlin.math.cos(v * 4f - t * 0.5f + u * 2f)
                        fog *= 0.35f + 0.65f * (1f - v)
                        fog += (
                            hash21(
                                floor(u * 24f),
                                floor(v * 16f) + floor(elapsedSeconds * 0.5f)
                            ) - 0.5f
                            ) * 0.25f
                        var c = mix(original, grayOf(original), 0.45f)
                        c = FloatArray(3) { c[it] * 0.82f + 0.18f }
                        effected = mix(
                            c, floatArrayOf(0.88f, 0.90f, 0.92f),
                            fog.coerceIn(0f, 1f) * 0.55f
                        )
                    }
                    34 -> {
                        // Portrait Enhance: deterministic soft-focus grade only.
                        var c = mix(original, studioBlurAt(u, v, 5f), 0.35f)
                        c = mix(c, mul(c, 1.06f, 1f, 0.94f), 0.55f)
                        c = addScalar(c, smoothstep(0.7f, 1.1f, luma(c)) * 0.10f)
                        effected = mix(grayOf(c), c, 1.08f)
                    }
                    35 -> {
                        // Background Blur: radial focus blur, centre stays sharp.
                        val dx = (u - 0.5f) * aspect
                        val dy = v - 0.5f
                        val dist = (kotlin.math.sqrt(dx * dx + dy * dy) * 1.6f - 0.25f)
                            .coerceIn(0f, 1f)
                        effected = mix(
                            original, studioBlurAt(u, v, 2f + dist * 14f), dist * 0.9f
                        )
                    }
                    36 -> {
                        // Dramatic Lighting: S-curve, highlight bloom, dark vignette.
                        var c = FloatArray(3) {
                            val v0 = original[it]
                            v0 * v0 * (3f - 2f * v0)
                        }
                        c = mix(c, original, 0.25f)
                        c = FloatArray(3) { (c[it] - 0.5f) * 1.35f + 0.5f }
                        c = mul(c, 1.05f, 0.98f, 0.90f)
                        c = add(
                            c, studioBlurAt(u, v, 10f),
                            smoothstep(0.6f, 1.1f, luma(original)) * 0.45f
                        )
                        val dx = u - 0.5f
                        val dy = v - 0.5f
                        effected = scale(c, 1f - (dx * dx + dy * dy) * 1.1f)
                    }
                    42 -> {
                        // CPU mirror of dashMagnifierLook at the default
                        // controls (factor/vertical/horizontal 0.5, blur
                        // 0.35), so the picker card shows the real lens:
                        // magnified inside, blurred outside, dashed ring.
                        val factor = 0.5f
                        val centerU = 0.5f
                        val centerV = 0.5f
                        val safeAspect = maxOf(aspect, 0.05f)
                        val radius = safeAspect * (0.10f + (0.30f - 0.10f) * factor)
                        val magnification = 1f + (2f - 1f) * factor
                        val du = u - centerU
                        val dv = v - centerV
                        val px = du * safeAspect
                        val dist = kotlin.math.sqrt(px * px + dv * dv)
                        val angle = kotlin.math.atan2(dv, px)
                        val wobble = 1f +
                            0.045f * kotlin.math.sin(2f * angle + elapsedSeconds * 1.7f) +
                            0.040f * kotlin.math.sin(3f * angle - elapsedSeconds * 2.3f) +
                            0.025f * kotlin.math.sin(5f * angle + elapsedSeconds * 3.1f)
                        val boundary = maxOf(radius * wobble, 0.001f)
                        val r = dist / boundary
                        val warp = Math.pow(r.coerceIn(0f, 1f).toDouble(), 2.5).toFloat()
                        val sampleScale = mixScalar(1f / magnification, 0.95f, warp * 0.9f)
                        val inside = sampleUv(
                            (centerU + du * sampleScale).coerceIn(0.001f, 0.999f),
                            (centerV + dv * sampleScale).coerceIn(0.001f, 0.999f)
                        )
                        val blurPx = 18f * 0.35f
                        val bx = blurPx / width
                        val by = blurPx / height
                        val outside = FloatArray(3) { channel ->
                            sampleUv(u, v)[channel] * 0.227027f +
                                sampleUv(u + bx, v)[channel] * 0.194595f +
                                sampleUv(u - bx, v)[channel] * 0.194595f +
                                sampleUv(u, v + by)[channel] * 0.121313f +
                                sampleUv(u, v - by)[channel] * 0.121313f +
                                sampleUv(u + bx, v + by)[channel] * 0.065116f +
                                sampleUv(u - bx, v - by)[channel] * 0.065116f +
                                sampleUv(u + bx, v - by)[channel] * 0.065116f +
                                sampleUv(u - bx, v + by)[channel] * 0.065116f
                        }
                        var color = mix(inside, outside, smoothstep(0.97f, 1.05f, r))
                        val shadow = smoothstep(1f, 1.03f, r) *
                            (1f - smoothstep(1.03f, 1.12f, r))
                        color = FloatArray(3) { color[it] * (1f - shadow * 0.22f) }
                        val ringHalf = 0.026f + 0.010f * factor
                        val ringBand = 1f - smoothstep(
                            ringHalf * 0.55f, ringHalf, kotlin.math.abs(r - 1f)
                        )
                        val dashPhase = fract(angle / 6.2831853f * 28f + elapsedSeconds * 0.06f)
                        val dash = smoothstep(0.03f, 0.10f, dashPhase) *
                            (1f - smoothstep(0.52f, 0.59f, dashPhase))
                        effected = mix(color, floatArrayOf(1f, 1f, 1f), ringBand * dash * 0.96f)
                    }
                    43 -> {
                        // 1994: warm camcorder grade, deterministic chroma grain and scan roll.
                        var c = mix(original, grayOf(original), 0.18f)
                        c = mul(c, 1.10f, 1.02f, 0.88f)
                        c = floatArrayOf(c[0] - 0.02f, c[1], c[2] + 0.05f)
                        val grain = (hash21(x + elapsedSeconds * 61.7f, y + elapsedSeconds * 61.7f) - 0.5f) * 0.06f
                        val scan = 0.5f + 0.5f * kotlin.math.sin(v * 900f - elapsedSeconds * 6f)
                        effected = scale(addScalar(c, grain), 1f - scan * 0.06f)
                    }
                    44 -> {
                        // 3D Glasses: red/cyan channels sampled at opposite chromatic offsets.
                        val offsetScale = if (aspect < 1f) 1f else 0.6f
                        val offsetU = 0.006f * offsetScale
                        val offsetV = -0.004f * offsetScale
                        effected = floatArrayOf(
                            sampleUv(u + offsetU, v + offsetV)[0],
                            original[1],
                            sampleUv(u - offsetU, v - offsetV)[2]
                        )
                    }
                    45 -> {
                        // Acid Blotter: oversaturated magenta grade with a moving edge bloom.
                        var c = mul(original, 1.35f, 0.95f, 1.45f)
                        c = mix(grayOf(c), c, 1.5f)
                        val acidU = u + 0.012f * kotlin.math.sin(elapsedSeconds * 3.1f)
                        val acidV = v + 0.012f * kotlin.math.cos(elapsedSeconds * 2.7f)
                        val edge = smoothstep(
                            0.75f, 1f,
                            kotlin.math.sqrt((acidU - 0.5f) * (acidU - 0.5f) + (acidV - 0.5f) * (acidV - 0.5f))
                        ) * 0.5f
                        effected = add(mix(c, floatArrayOf(1f, 0.2f, 1f), edge), c, 0.25f)
                    }
                    46 -> {
                        // App Window: dark browser chrome and inset preview frame.
                        val winBar = smoothstep(0.16f, 0.17f, v) *
                            (1f - smoothstep(0.20f, 0.21f, v))
                        val centerX = minOf(kotlin.math.abs(u - 0.5f), 0.5f)
                        val centerY = minOf(kotlin.math.abs(v - 0.5f), 0.5f)
                        val winGap = (1f - smoothstep(0.02f, 0.05f, centerX)) *
                            (1f - smoothstep(0.02f, 0.05f, centerY))
                        val c = mix(original, floatArrayOf(0.08f, 0.10f, 0.16f), winBar * 0.85f)
                        effected = mix(c, floatArrayOf(0.12f, 0.14f, 0.20f), winGap * 0.55f)
                    }
                    47 -> {
                        // Aura: soft purple falloff plus bloom, leaving the centre sharp.
                        val dx = (u - 0.5f) * aspect
                        val dy = v - 0.5f
                        val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                        val edge = 1f - smoothstep(0.35f, 0.75f, radius)
                        var aura = add(original, floatArrayOf(0.35f, 0.20f, 0.85f),
                            edge.pow(1.6f) * 0.8f)
                        aura = add(aura, studioBlurAt(u, v, 10f), 0.25f)
                        effected = mix(original, aura, 0.85f)
                    }
                    48 -> {
                        // Blurred: slowly drifting sample offset with stronger lower-frame haze.
                        val fogFall = smoothstep(0.4f, 1f, v)
                        val fogU = u + kotlin.math.sin(elapsedSeconds * 0.8f) * 0.03f * fogFall
                        val fogV = v + kotlin.math.cos(elapsedSeconds * 0.6f) * 0.03f * fogFall
                        effected = mix(original, sampleUv(fogU, fogV), 0.45f + 0.4f * fogFall)
                    }
                    49 -> {
                        // Camera Shake: deterministic displaced channels and intermittent grayscale lines.
                        val shake = if (hash21(floor(elapsedSeconds * 12f), 3.7f) >= 0.7f) 0.012f else 0f
                        val shakeU = kotlin.math.sin(elapsedSeconds * 40f) * shake
                        val shakeV = kotlin.math.cos(elapsedSeconds * 37f) * shake
                        var c = floatArrayOf(
                            sampleUv(u + shakeU, v + shakeV)[0], original[1],
                            sampleUv(u - shakeU, v - shakeV)[2]
                        )
                        val glitch = if (hash21(floor(v * 220f), floor(elapsedSeconds * 24f)) >= 0.965f) 0.7f else 0f
                        c = mix(c, grayOf(c), glitch)
                        effected = c
                    }
                }
                val packed = input[y * width + x]
                output[y * width + x] = Color.argb(
                    Color.alpha(packed),
                    (mixScalar(original[0], effected[0], intensity).coerceIn(0f, 1f) * 255f + 0.5f).toInt(),
                    (mixScalar(original[1], effected[1], intensity).coerceIn(0f, 1f) * 255f + 0.5f).toInt(),
                    (mixScalar(original[2], effected[2], intensity).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                )
            }
        }
        return Bitmap.createBitmap(output, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun color(pixel: Int, r: Float, g: Float, b: Float, graded: FloatArray, blend: Float) = Color.argb(Color.alpha(pixel), ((r + (graded[0].coerceIn(0f,1f)-r)*blend)*255f+.5f).toInt(), ((g + (graded[1].coerceIn(0f,1f)-g)*blend)*255f+.5f).toInt(), ((b + (graded[2].coerceIn(0f,1f)-b)*blend)*255f+.5f).toInt())
    private fun luma(c: FloatArray) = .299f*c[0] + .587f*c[1] + .114f*c[2]
    private fun distance(a: FloatArray, b: FloatArray) = kotlin.math.sqrt((a[0]-b[0])*(a[0]-b[0])+(a[1]-b[1])*(a[1]-b[1])+(a[2]-b[2])*(a[2]-b[2]))
    private fun mixScalar(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun mix(a: FloatArray, b: FloatArray, t: Float) = FloatArray(3) { a[it] + (b[it] - a[it]) * t }
    private fun add(a: FloatArray, b: FloatArray, t: Float) = FloatArray(3) { a[it] + b[it] * t }
    private fun fract(value: Float) = value - floor(value)
    private fun hash21(x: Float, y: Float): Float {
        var px = fract(x * 123.34f)
        var py = fract(y * 456.21f)
        val dot = px * (px + 45.32f) + py * (py + 45.32f)
        px += dot
        py += dot
        return fract(px * py)
    }

    private fun addHeart(base: FloatArray, u: Float, v: Float, centerU: Float, centerV: Float, size: Float, color: FloatArray): FloatArray {
        val px = kotlin.math.abs((u - centerU) / size)
        val py = (centerV - v) / size
        val a = px * px + py * py - 1f
        val heart = a * a * a - px * px * py * py * py
        val shape = 1f - smoothstep(-0.025f, 0.035f, heart)
        val shineX = px - (-0.27f)
        val shineY = py - 0.38f
        val shine = 1f - smoothstep(0f, 0.24f, kotlin.math.sqrt(shineX * shineX + shineY * shineY))
        val highlighted = FloatArray(3) { minOf(color[it] * (1f + shine * 0.28f), 1f) }
        return mix(base, highlighted, shape * 0.92f)
    }

    private fun basePreset(id: String, r: Float, g: Float, b: Float, luma: Float): FloatArray = when (id) {
        "filter_soft_warm" -> floatArrayOf(
            max0(r * 1.06f + 0.018f).pow(0.96f),
            max0(g * 1.01f + 0.006f).pow(0.96f),
            max0(b * 0.94f - 0.012f).pow(0.96f),
        )
        "filter_cool" -> floatArrayOf(
            r * 0.91f + 0.008f * (1f - luma),
            g + 0.018f * (1f - luma),
            b * 1.10f + 0.035f * (1f - luma),
        )
        "filter_faded" -> {
            val mutedR = luma + (r - luma) * 0.76f
            val mutedG = luma + (g - luma) * 0.76f
            val mutedB = luma + (b - luma) * 0.76f
            floatArrayOf(0.075f + (mutedR * 0.86f + 0.10f - 0.075f) * 0.92f,
                0.075f + (mutedG * 0.86f + 0.10f - 0.075f) * 0.92f,
                0.075f + (mutedB * 0.86f + 0.10f - 0.075f) * 0.92f)
        }
        "filter_amber" -> floatArrayOf(r * 1.12f + 0.035f, g * 1.01f + 0.012f, b * 0.83f - 0.022f)
        "filter_rose" -> floatArrayOf(r * 1.045f + 0.018f, g * 0.94f + 0.003f, b + 0.021f)
        "filter_mint" -> floatArrayOf(r * 0.91f + 0.012f, g * 1.035f + 0.025f, b * 0.98f + 0.018f)
        "filter_teal_orange" -> {
            val shadows = 1f - smoothstep(0.18f, 0.72f, luma)
            val highlights = smoothstep(0.24f, 0.82f, luma)
            floatArrayOf(r - 0.015f * shadows + 0.075f * highlights,
                g + 0.035f * shadows + 0.018f * highlights,
                b + 0.055f * shadows - 0.025f * highlights)
        }
        "filter_crisp" -> {
            val cr = (r - 0.5f) * 1.12f + 0.5f
            val cg = (g - 0.5f) * 1.12f + 0.5f
            val cb = (b - 0.5f) * 1.12f + 0.5f
            val gray = 0.299f * cr + 0.587f * cg + 0.114f * cb
            floatArrayOf(gray + (cr - gray) * 1.08f, gray + (cg - gray) * 1.08f, gray + (cb - gray) * 1.08f)
        }
        "filter_matte" -> floatArrayOf((r - 0.5f) * 0.88f + 0.5f + 0.055f,
            (g - 0.5f) * 0.88f + 0.5f + 0.048f,
            (b - 0.5f) * 0.88f + 0.5f + 0.045f)
        "filter_bw_contrast" -> {
            val gray = ((luma - 0.5f) * 1.42f + 0.5f).coerceIn(0f, 1f)
            floatArrayOf(gray, gray, gray)
        }
        "filter_sepia" -> floatArrayOf(luma * 1.12f + 0.025f, luma * 0.91f + 0.012f, luma * 0.70f)
        "filter_lavender" -> floatArrayOf(r * 0.98f + 0.018f, g * 0.91f + 0.012f, b * 1.08f + 0.035f)
        else -> floatArrayOf(r, g, b)
    }

    private fun centerCrop(source: Bitmap): Bitmap {
        val side = minOf(source.width, source.height).coerceAtLeast(1)
        val left = (source.width - side) / 2
        val top = (source.height - side) / 2
        val cropped = Bitmap.createBitmap(source, left, top, side, side)
        val scaled = Bitmap.createScaledBitmap(cropped, SIZE, SIZE, true)
        if (cropped !== source && cropped !== scaled) cropped.recycle()
        return scaled
    }

    private fun bundledSample(context: Context): Bitmap {
        val options = BitmapFactory.Options().apply { inSampleSize = 4 }
        val decoded = BitmapFactory.decodeResource(context.resources, R.drawable.filter_sample_portrait, options)
            ?: return Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        return centerCrop(decoded).also { if (it !== decoded) decoded.recycle() }
    }

    private fun max0(value: Float) = value.coerceAtLeast(0f)
    private const val SCAN_GLITCH_SAMPLE_TIME_SECONDS = 0.41f
    private fun smoothstep(edge0: Float, edge1: Float, value: Float): Float {
        val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
