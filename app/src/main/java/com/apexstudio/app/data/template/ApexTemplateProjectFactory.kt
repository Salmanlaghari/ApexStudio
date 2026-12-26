package com.apexstudio.app.data.template

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.net.Uri
import com.apexstudio.app.data.audio.FreeRoyaltyMusic
import com.apexstudio.app.data.background.WallpaperCatalogRepository
import com.apexstudio.app.data.premium.ApexPremiumMusic
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.ClipAnimationSettings
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.SpeedCurveMath
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.VideoFitMode
import com.apexstudio.app.data.template.v2.TemplateV2
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Turns one of the 512 templates into a REAL [Project] using the existing
 * TemplateEngine collage pattern:
 *
 *  - track 0: opaque backdrop IMAGE clip for the whole template duration
 *    (installed SHA-verified wallpaper when present, otherwise a generated
 *    opaque aurora PNG in filesDir) carrying the title/subtitle text;
 *  - track 1: one OVERLAY video slot per template slot, inset by the
 *    backdrop margin (pipScale), at the exact slot window, with the slot
 *    LUT in [GpuFilterConfig.filterPresetId] (preview + export), the slot
 *    speed as flat speedPoints, and the slot transition as a clip
 *    in-animation over the opaque backdrop — never black, and never the
 *    packed junction compositor;
 *  - one durable royalty [AudioTrack] (WAV copied out of cache into
 *    filesDir so it survives cache clears).
 *
 * Slot durations are exact: each slot consumes `durationMs * speed` of
 * source (sequential cursor through the picked video, wrapping to the
 * start when it runs out), so the overlay timeline duration equals the
 * slot duration. A source shorter than one slot is slowed to fill it.
 *
 * Honest limit: per-slot FX is a colour-grade approximation through
 * [GpuFilterConfig] (the same config preview and export read), because
 * overlay workspace FX does not reach export. LUT, backdrop, text, music,
 * timing and speed are exact; the FX shader look itself is approximated
 * by its colour grade, and the gallery says so.
 *
 * Callers must invoke this off the main thread (file generation + hashing).
 */
object ApexTemplateProjectFactory {

    private const val BACKGROUNDS_DIR = "template-backgrounds"
    private const val MUSIC_DIR = "template-music"

    /**
     * Durable royalty WAV in `filesDir/template-music/<trackId>.wav`.
     * FreeRoyaltyMusic generates into cacheDir; the copy here survives
     * process death and cache clears. Regenerated when missing/short.
     */
    fun musicFileFor(context: Context, template: ApexTemplate): File {
        // Premium templates ship an exact-length PCM loop (10/15/30s) in
        // filesDir; legacy templates copy the base royalty WAV.
        if (template.musicTrack.source == "premium-royalty") {
            return ApexPremiumMusic.ensureExactWav(
                context, template.musicTrack.id, template.totalDurationMs
            )
        }
        val track = FreeRoyaltyMusic.CATALOG.firstOrNull { it.id == template.musicTrack.id }
            ?: error("Template ${template.id} references unknown royalty track ${template.musicTrack.id}")
        val dir = File(context.filesDir, MUSIC_DIR).apply { mkdirs() }
        val destination = File(dir, "${track.id}.wav")
        if (!destination.exists() || destination.length() <= 5000L) {
            // Kilo #563: musicFileFor throws by contract; Home's
            // prepare flow catches it into the Could-not-prepare dialog.
            val source = runCatching {
                FreeRoyaltyMusic.getTrackFile(context, track)
            }.getOrElse { error("Template music tayyar nahi ho saki, dobara try karo") }
            val tmp = File(dir, "${track.id}.wav.tmp")
            source.inputStream().use { input ->
                tmp.outputStream().use { out -> input.copyTo(out) }
            }
            if (!tmp.renameTo(destination)) {
                tmp.copyTo(destination, overwrite = true)
                tmp.delete()
            }
        }
        check(destination.length() > 5000L) { "Royalty music file for ${track.id} is empty" }
        return destination
    }

    /**
     * Backdrop file for [template]: the installed SHA-verified wallpaper
     * when its pin matches the template, otherwise a deterministic opaque
     * aurora PNG (720x1280 portrait / 1280x720 landscape) generated into
     * `filesDir/template-backgrounds/<templateId>.png`. Never black.
     */
    fun backdropFileFor(context: Context, template: ApexTemplate): File {
        val installed = if (template.themeBackground.mode == "WALLPAPER") {
            WallpaperCatalogRepository
                .resolveInstalledWallpaper(context, template.themeBackground.wallpaperAssetId)
        } else null
        if (installed != null &&
            installed.asset.sha256.lowercase() == template.themeBackground.sha256.lowercase() &&
            installed.file.exists() && installed.file.length() > 0L
        ) {
            return installed.file
        }
        val dir = File(context.filesDir, BACKGROUNDS_DIR).apply { mkdirs() }
        val file = File(dir, "${template.id}.png")
        if (file.exists() && file.length() > 0L) return file
        val portrait = template.aspectRatio == "9:16"
        val width = if (portrait) 720 else 1280
        val height = if (portrait) 1280 else 720
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            val start = template.themeBackground.fallbackStartArgb.toInt()
            val end = template.themeBackground.fallbackEndArgb.toInt()
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(start, end, start),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
            // Deterministic aurora blobs seeded by the wallpaper pin, so
            // every template keeps its own backdrop across regenerations.
            val seed = MessageDigest.getInstance("SHA-256")
                .digest(template.themeBackground.sha256.ifEmpty { template.id }
                    .toByteArray(Charsets.UTF_8))
                .take(8).fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xFFL) }
            val rng = java.util.Random(seed)
            repeat(5) {
                val cx = rng.nextFloat() * width
                val cy = rng.nextFloat() * height
                val radius = min(width, height) * (0.18f + rng.nextFloat() * 0.28f)
                val hue = rng.nextInt(360).toFloat()
                val alpha = 24 + rng.nextInt(40)
                val blob = Color.HSVToColor(
                    floatArrayOf(hue, 0.35f + rng.nextFloat() * 0.4f, 0.75f + rng.nextFloat() * 0.25f)
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(alpha, Color.red(blob), Color.green(blob), Color.blue(blob))
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                }
                canvas.drawCircle(cx, cy, radius, paint)
            }
            // Premium backdrop modes: GRID lines / BOKEH blooms over the
            // same opaque gradient (WALLPAPER/GRADIENT keep aurora look).
            when (template.themeBackground.mode) {
                "GRID" -> {
                    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = template.themeBackground.fallbackEndArgb.toInt()
                        alpha = 90; strokeWidth = 2f
                    }
                    var gx = 40f
                    while (gx < width) { canvas.drawLine(gx, 0f, gx, height.toFloat(), line); gx += 40f }
                    var gy = 40f
                    while (gy < height) { canvas.drawLine(0f, gy, width.toFloat(), gy, line); gy += 40f }
                }
                "BOKEH" -> {
                    val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = template.themeBackground.fallbackEndArgb.toInt(); alpha = 52
                    }
                    val brng = java.util.Random(seed)
                    repeat(9) {
                        canvas.drawCircle(
                            brng.nextFloat() * width, brng.nextFloat() * height,
                            min(width, height) * (0.05f + brng.nextFloat() * 0.08f), glow
                        )
                    }
                }
            }
            val tmp = File(dir, "${template.id}.png.tmp")
            tmp.outputStream().use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    "Backdrop PNG encode failed for ${template.id}"
                }
            }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        } finally {
            bitmap.recycle()
        }
        check(file.length() > 0L) { "Backdrop file for ${template.id} is empty" }
        return file
    }

    /**
     * Build the applied project. [source] must be the user's picked VIDEO
     * clip; [base] supplies project identity. The result replaces clips,
     * transitions and audio with the template's, so Apply always lands the
     * full template (backdrop + slots + text + music) in the project.
     */
    fun buildProject(
        context: Context,
        base: Project,
        source: MediaClip,
        template: ApexTemplate
    ): Project {
        val reasons = ApexTemplateCatalog.reasonsFor(template)
        require(reasons.isEmpty()) { "Template ${template.id} is not usable: $reasons" }
        require(source.type == ClipType.VIDEO) { "Template Apply needs a video clip" }
        val span = (source.trimEndMs - source.trimStartMs).coerceAtLeast(0L)
        require(span > 0L) { "Picked video has no playable span" }

        val total = template.totalDurationMs
        val style = template.textStyle
        val backdrop = MediaClip(
            id = template.id + "-bg",
            name = "Template background · ${template.themeBackground.name}",
            uri = Uri.fromFile(backdropFileFor(context, template)).toString(),
            durationMs = total,
            trimStartMs = 0L,
            trimEndMs = total,
            trackIndex = 0,
            type = ClipType.IMAGE,
            timelineOffsetMs = 0L,
            textOverlays = listOf(
                TextOverlay(
                    id = template.id + "-title",
                    text = style.sampleTitle,
                    x = style.titleX,
                    y = style.titleY,
                    sizeScale = style.titleSizeScale,
                    colorArgb = style.titleColorArgb,
                    shadowColorArgb = 0xFF000000L,
                    fontFamily = style.fontFamily,
                    isBold = style.isBold,
                    isItalic = style.isItalic,
                    startMs = 0L,
                    endMs = total * 45L / 100L,
                    bgArgb = style.bgArgb,
                    letterSpacingEm = style.letterSpacingEm,
                    animationType = style.titleAnimation,
                    animationDurationMs = 700L,
                    outroAnimationType = "FADE_OUT",
                    outroAnimationDurationMs = 500L,
                    textAlign = style.textAlign,
                    projectTextLayerId = template.id + "-title",
                    rangeEndExclusive = true
                ),
                TextOverlay(
                    id = template.id + "-subtitle",
                    text = style.sampleSubtitle,
                    x = style.subtitleX,
                    y = style.subtitleY,
                    sizeScale = style.subtitleSizeScale,
                    colorArgb = style.subtitleColorArgb,
                    shadowColorArgb = 0xFF000000L,
                    fontFamily = style.fontFamily,
                    isBold = style.isBold,
                    isItalic = style.isItalic,
                    startMs = total * 36L / 100L,
                    endMs = total,
                    bgArgb = style.bgArgb,
                    letterSpacingEm = style.letterSpacingEm,
                    animationType = style.subtitleAnimation,
                    animationDurationMs = 650L,
                    outroAnimationType = "FADE_OUT",
                    outroAnimationDurationMs = 500L,
                    textAlign = style.textAlign,
                    projectTextLayerId = template.id + "-subtitle",
                    rangeEndExclusive = true
                )
            ),
            videoFitMode = VideoFitMode.COVER
        )

        val windows = ApexTemplateMath.slotWindows(template)
        val pipScale = (1f - 2f * template.themeBackground.inset).coerceIn(0.5f, 0.9f)
        var cursor = 0L
        val slotClips = template.clipSlots.mapIndexed { index, slot ->
            val speed = SpeedCurveMath.sanitizeConstantSpeed(slot.speed)
            val sourceNeeded = (slot.durationMs * speed).roundToLong().coerceAtLeast(1L)
            val trimStart: Long
            val trimEnd: Long
            val effectiveSpeed: Float
            if (sourceNeeded > span) {
                // Source shorter than this slot: slow the whole span to
                // fill the exact slot duration instead of leaving a gap.
                trimStart = source.trimStartMs
                trimEnd = source.trimEndMs
                effectiveSpeed = SpeedCurveMath.sanitizeConstantSpeed(
                    span.toFloat() / slot.durationMs.toFloat()
                )
                cursor = 0L
            } else {
                // Sequential cursor through the picked video, wrapping to
                // the start when the next shot would run past the end.
                var start = cursor
                if (start + sourceNeeded > span) start = 0L
                trimStart = source.trimStartMs + start
                trimEnd = trimStart + sourceNeeded
                effectiveSpeed = speed
                cursor = start + sourceNeeded
                if (cursor >= span) cursor = 0L
            }
            MediaClip(
                id = template.id + "-slot-" + index,
                name = template.name + " · Shot " + (index + 1),
                uri = source.uri,
                durationMs = source.durationMs,
                trimStartMs = trimStart,
                trimEndMs = trimEnd,
                thumbnail = null,
                trackIndex = 1,
                type = ClipType.OVERLAY,
                timelineOffsetMs = windows[index].startMs,
                speedPoints = if (effectiveSpeed == 1f) emptyList()
                else SpeedCurveMath.flat(effectiveSpeed),
                gpuFilterConfig = fxGrade(
                    filterPresetId = slot.filter,
                    filterIntensity = slot.filterIntensity,
                    effect = slot.effect,
                    effectIntensity = slot.effectIntensity
                ),
                clipAnimation = ClipAnimationSettings(
                    inPreset = ApexTemplateMath.clipAnimationPresetFor(slot.transition),
                    durationMs = slot.transitionDurationMs
                        .coerceIn(100L, maxOf(100L, slot.durationMs / 2L)),
                    intensity = 1f
                ),
                pipX = 0.5f,
                pipY = 0.5f,
                pipScale = pipScale,
                pipOpacity = 1f,
                overlayAspect = template.aspectFloat,
                overlayVolume = 0f,
                videoFitMode = VideoFitMode.COVER
            )
        }

        val fade = min(500L, total / 8L)
        val music = AudioTrack(
            id = template.id + "-music-" + UUID.randomUUID().toString(),
            name = template.musicTrack.title,
            uri = Uri.fromFile(musicFileFor(context, template)).toString(),
            volume = 0.85f,
            trimStartMs = 0L,
            trimEndMs = min(total, template.musicTrack.durationMs),
            startTimeMs = 0L,
            sourceDurationMs = template.musicTrack.durationMs,
            fadeInMs = fade,
            fadeOutMs = fade,
            kind = AudioTrack.Kind.MUSIC
        )

        return base.copy(
            name = template.name,
            durationMs = total,
            clips = listOf(backdrop) + slotClips,
            transitions = emptyList(),
            audioTracks = listOf(music),
            videoAspectRatio = template.aspectFloat
        )
    }

    /**
     * Per-slot look: exact LUT ([GpuFilterConfig.filterPresetId] +
     * intensity, read by preview and export) plus the FX approximated as
     * a colour grade in the same config. See the honest limit above.
     */
    private fun fxGrade(
        filterPresetId: String,
        filterIntensity: Float,
        effect: String,
        effectIntensity: Float
    ): GpuFilterConfig {
        val base = GpuFilterConfig(
            filterPresetId = filterPresetId,
            filterIntensity = filterIntensity.coerceIn(0f, 1f)
        )
        val i = effectIntensity.coerceIn(0f, 1f)
        if (i <= 0f) return base
        val d = fxDelta(effect)
        return base.copy(
            brightness = (base.brightness + d.brightness * i).coerceIn(-0.5f, 0.5f),
            contrast = (base.contrast + d.contrast * i).coerceIn(0.5f, 1.6f),
            saturation = (base.saturation + d.saturation * i).coerceIn(0.2f, 2.0f),
            temperature = (base.temperature + d.temperature * i).coerceIn(3500f, 6500f),
            tint = (base.tint + d.tint * i).coerceIn(-60f, 60f),
            exposure = (base.exposure + d.exposure * i).coerceIn(-0.5f, 0.5f),
            vibrance = (base.vibrance + d.vibrance * i).coerceIn(-0.6f, 0.6f),
            clarity = (base.clarity + d.clarity * i).coerceIn(-0.6f, 0.6f),
            sharpness = (base.sharpness + d.sharpness * i).coerceIn(-0.5f, 0.5f),
            grain = (base.grain + d.grain * i).coerceIn(0f, 1f),
            vignette = (base.vignette + d.vignette * i).coerceIn(0f, 1f)
        )
    }

    private data class FxDelta(
        val brightness: Float = 0f,
        val contrast: Float = 0f,
        val saturation: Float = 0f,
        val temperature: Float = 0f,
        val tint: Float = 0f,
        val exposure: Float = 0f,
        val vibrance: Float = 0f,
        val clarity: Float = 0f,
        val sharpness: Float = 0f,
        val grain: Float = 0f,
        val vignette: Float = 0f
    )

    private fun fxDelta(effect: String): FxDelta = when (effect) {
        "anamorphic" -> FxDelta(saturation = 0.15f, clarity = 0.2f)
        "bleach_bypass" -> FxDelta(saturation = -0.45f, contrast = 0.25f, brightness = 0.05f)
        "bloom", "glow_diffuse", "halation", "sun_beam" ->
            FxDelta(brightness = 0.12f, contrast = -0.08f, saturation = 0.1f)
        "bokeh_overlay", "soft_blur", "radial_blur", "tilt_shift" ->
            FxDelta(clarity = -0.3f, contrast = -0.05f, sharpness = -0.2f)
        "camera_wobble", "shake" -> FxDelta(clarity = 0.1f)
        "chromatic", "rgb_jitter" -> FxDelta(saturation = 0.25f, tint = 18f)
        "datamosh", "glitch", "pixel_sort" -> FxDelta(saturation = 0.35f, contrast = 0.2f, tint = -14f)
        "dust_scratches", "film_grain" ->
            FxDelta(saturation = -0.18f, contrast = 0.08f, temperature = 350f, grain = 0.5f)
        "vhs", "scanlines" ->
            FxDelta(saturation = -0.15f, contrast = 0.06f, temperature = 200f, grain = 0.35f)
        "kaleidoscope", "prism" -> FxDelta(saturation = 0.4f, vibrance = 0.3f)
        "lens_flare", "light_leak" -> FxDelta(brightness = 0.1f, temperature = 500f, saturation = 0.08f)
        "motion_streak" -> FxDelta(clarity = -0.15f, saturation = 0.1f)
        "sparkle" -> FxDelta(brightness = 0.06f, sharpness = 0.25f, saturation = 0.12f)
        "strobe" -> FxDelta(contrast = 0.3f, brightness = 0.08f)
        "technicolor_strip" -> FxDelta(saturation = 0.45f, vibrance = 0.25f, temperature = 250f)
        "vignette" -> FxDelta(brightness = -0.06f, contrast = 0.12f, vignette = 0.6f)
        else -> FxDelta()
    }

    /**
     * Build a project from a v2 [TemplateV2]. Mirrors [buildProject] but
     * reads slot durations, filters and effects from the v2 slot shape so
     * Apply lands real timeline slots with effect/filter/animation.
     */
    fun buildProjectV2(
        context: Context,
        base: Project,
        source: MediaClip,
        template: TemplateV2
    ): Project {
        require(source.type == ClipType.VIDEO) { "Template Apply needs a video clip" }
        val span = (source.trimEndMs - source.trimStartMs).coerceAtLeast(0L)
        require(span > 0L) { "Picked video has no playable span" }
        val total = (template.durationSec * 1000L).coerceAtLeast(1000L)
        val slots = template.slots.ifEmpty { emptyList() }
        // Compute slot windows sequentially.
        val windows = mutableListOf<Pair<Long, Long>>()
        var cursor = 0L
        for (slot in slots) {
            val dur = (slot.sec * 1000L).coerceAtLeast(500L)
            val start = cursor
            val end = (start + dur).coerceAtMost(total)
            windows += start to end
            cursor = end
            if (cursor >= total) cursor = 0L
        }
        val pipScale = 0.85f
        var srcCursor = 0L
        val slotClips = slots.mapIndexed { index, slot ->
            val durMs = (slot.sec * 1000L).coerceAtLeast(500L)
            val speed = 1f
            val sourceNeeded = (durMs * speed).roundToLong().coerceAtLeast(1L)
            val trimStart: Long
            val trimEnd: Long
            var effectiveSpeed = speed
            if (sourceNeeded > span) {
                trimStart = source.trimStartMs
                trimEnd = source.trimEndMs
                effectiveSpeed = SpeedCurveMath.sanitizeConstantSpeed(span.toFloat() / durMs.toFloat())
                srcCursor = 0L
            } else {
                var start = srcCursor
                if (start + sourceNeeded > span) start = 0L
                trimStart = source.trimStartMs + start
                trimEnd = trimStart + sourceNeeded
                effectiveSpeed = speed
                srcCursor = start + sourceNeeded
                if (srcCursor >= span) srcCursor = 0L
            }
            val (wStart, _) = windows.getOrElse(index) { 0L to durMs }
            MediaClip(
                id = template.id + "-slot-" + index,
                name = template.name + " · Shot " + (index + 1),
                uri = source.uri,
                durationMs = source.durationMs,
                trimStartMs = trimStart,
                trimEndMs = trimEnd,
                thumbnail = null,
                trackIndex = 1,
                type = ClipType.OVERLAY,
                timelineOffsetMs = wStart,
                speedPoints = if (effectiveSpeed == 1f) emptyList() else SpeedCurveMath.flat(effectiveSpeed),
                gpuFilterConfig = fxGrade(
                    filterPresetId = slot.filter,
                    filterIntensity = 0.85f,
                    effect = slot.effect,
                    effectIntensity = 0.7f
                ),
                clipAnimation = ClipAnimationSettings(
                    inPreset = ApexTemplateMath.clipAnimationPresetFor(slot.transition),
                    durationMs = 500L.coerceIn(100L, durMs / 2L),
                    intensity = 1f
                ),
                pipX = 0.5f,
                pipY = 0.5f,
                pipScale = pipScale,
                pipOpacity = 1f,
                overlayAspect = try { template.aspectRatio.split(":").let { it[0].toFloat() / it[1].toFloat() } } catch (e: Exception) { 9f / 16f },
                overlayVolume = 0f,
                videoFitMode = VideoFitMode.COVER
            )
        }
        val backdrop = MediaClip(
            id = template.id + "-bg",
            name = "Template background · " + template.name,
            uri = Uri.fromFile(
                // Reuse the v1 backdrop helper by constructing a minimal ApexTemplate-like path is not possible;
                // generate a simple opaque backdrop file via the same dir convention.
                File(context.filesDir, "template-backgrounds").apply { mkdirs() }.let { d ->
                    val f = File(d, template.id + ".png")
                    if (!f.exists() || f.length() == 0L) {
                        val bmp = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.parseColor("#1a1a2e"))
                        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        bmp.recycle()
                    }
                    f
                }
            ).toString(),
            durationMs = total,
            trimStartMs = 0L,
            trimEndMs = total,
            trackIndex = 0,
            type = ClipType.IMAGE,
            timelineOffsetMs = 0L,
            videoFitMode = VideoFitMode.COVER
        )
        return base.copy(
            name = template.name,
            durationMs = total,
            clips = listOf(backdrop) + slotClips,
            transitions = emptyList(),
            audioTracks = emptyList(),
            videoAspectRatio = try { template.aspectRatio.split(":").let { it[0].toFloat() / it[1].toFloat() } } catch (e: Exception) { 9f / 16f }
        )
    }
}
