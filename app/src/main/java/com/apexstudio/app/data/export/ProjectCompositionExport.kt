package com.apexstudio.app.data.export

import androidx.media3.common.util.Size
import androidx.media3.common.MimeTypes
import androidx.media3.effect.GlMatrixTransformation
import com.apexstudio.app.data.filter.FilterManifest
import com.apexstudio.app.data.filter.GpuFilterConfig
import com.apexstudio.app.data.filter.OneTapLooks
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.StickerOverlay
import com.apexstudio.app.domain.model.SpeedCurve
import com.apexstudio.app.domain.model.SpeedCurveMath
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.VideoCropSettings
import com.apexstudio.app.domain.model.VideoFitMode
import com.apexstudio.app.domain.model.VideoDrawingLayer
import com.apexstudio.app.domain.model.visibleVideoDrawingLayers
import com.apexstudio.app.domain.model.hasValidParameters
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.domain.model.toVideoAdjustments
import com.apexstudio.app.domain.model.hasValidParameters as hasValidChromaParameters
import com.apexstudio.app.domain.model.MaskModel
import com.apexstudio.app.domain.model.MaskShape
import com.apexstudio.app.data.color.ColorStudioGrade
import com.apexstudio.app.data.color.hasValidRenderParameters
import com.apexstudio.app.data.color.isProjectColorGradeTarget
import com.apexstudio.app.data.gl.PackedTransitionGlEffect
import java.io.File

/** Monotonic, finite progress for multi-phase project export (0..99% before completion). */
internal fun monotonicProjectExportProgress(previous: Float, reported: Float): Float {
    val safePrevious = previous.takeIf { it.isFinite() }?.coerceIn(0f, 0.99f) ?: 0f
    val safeReported = reported.takeIf { it.isFinite() }?.coerceIn(0f, 0.99f) ?: safePrevious
    return maxOf(safePrevious, safeReported)
}

/** Background replacement is baked into [MediaClip.uri]; never substitute or silently re-render it. */
internal fun backgroundReplaceExportIssue(clip: MediaClip): String? {
    val settings = clip.backgroundReplace ?: return null
    if (settings.sourceUri.isBlank()) {
        return "Video clip '${clip.name}' has background-replacement metadata without an original source URI."
    }
    if (clip.uri.isBlank() || clip.uri == settings.sourceUri) {
        return "Video clip '${clip.name}' has a background replacement that has not been applied to its media file."
    }
    if (settings.mode == com.apexstudio.app.domain.model.BackgroundReplaceMode.IMAGE && settings.imageUri.isNullOrBlank()) {
        return "Video clip '${clip.name}' has a background replacement without a usable wallpaper URI."
    }
    return null
}

/** Keep the project Color grade scoped to V1 video footage, even if still-image export is added later. */
internal fun projectColorStudioGradeForClip(
    clip: MediaClip,
    grade: ColorStudioGrade?
): ColorStudioGrade? = grade?.takeIf { clip.isProjectColorGradeTarget() }

/** Fail closed in selected-item export unless the caller confirmed a main-track video source. */
internal fun selectedClipColorStudioGradeForExportIfEligible(
    config: ExportEngine.ExportConfig
): ColorStudioGrade? = config.colorStudioGrade?.takeIf {
    !config.isPhotoExport && config.isProjectColorGradeTarget
}

/**
 * Fail-closed gate for the deliberately small sequential V1 export path.
 * Every item is accounted for; this never filters or silently normalizes clips.
 * Global project-state visual layers are checked by the caller separately.
 * (Freeze-frame clips additionally stat their frame file on disk — see
 * [freezeFrameImageFileExists] — so this is not a pure function.)
 */
internal fun projectCompositionUnsupportedReason(
    clips: List<MediaClip>,
    config: ExportEngine.ExportConfig
): String? {
    if (clips.isEmpty()) return "Project export needs at least one main-track video clip."
    if (config.colorStudioGrade?.hasValidRenderParameters() == false) {
        return "Project export has an invalid Color Studio grade; reset or adjust it before exporting."
    }

    clips.forEach { clip ->
        // True freeze frames are IMAGE clips on the main track and ARE
        // exportable (rendered as a held image segment). They get their own
        // fail-closed validation; every other non-video clip is rejected.
        if (clip.isFreezeFrame) {
            if (clip.trackIndex != 0) {
                return "Freeze frame '${clip.name}' must be on the main track to export."
            }
            if (clip.uri.isBlank()) {
                return "Freeze frame '${clip.name}' has no extracted frame image."
            }
            if (!freezeFrameImageFileExists(clip.uri)) {
                return "Freeze frame '${clip.name}' has no extracted frame image on disk; " +
                    "recreate the freeze frame before exporting."
            }
            if (clip.durationMs <= 0L || clip.trimStartMs < 0L ||
                clip.trimEndMs <= clip.trimStartMs || clip.trimEndMs > clip.durationMs
            ) {
                return "Freeze frame '${clip.name}' has an invalid duration."
            }
            if ((clip.frozenAtSourceTimeMs ?: -1L) < 0L) {
                return "Freeze frame '${clip.name}' is missing its source timestamp."
            }
            if (!clip.photoEdit.isDefault) {
                return "Freeze frame '${clip.name}' has photo-only edits that project export cannot render."
            }
            if (clip.gpuFilterConfig != GpuFilterConfig()) {
                return "Freeze frame '${clip.name}' has a video filter that project export cannot render on a still."
            }
            return@forEach
        }
        if (clip.type != ClipType.VIDEO || clip.trackIndex != 0) {
            val mediaKind = when (clip.type) {
                ClipType.IMAGE -> "photo"
                ClipType.OVERLAY -> "PiP/overlay video"
                ClipType.AUDIO -> "audio"
                ClipType.SFX -> "sound effect"
                ClipType.VIDEO -> "video outside the main track"
            }
            return "Project export supports main-track video clips only; '${clip.name}' is a $mediaKind."
        }
        if (clip.uri.isBlank()) return "Video clip '${clip.name}' has no media URI."
        if (clip.durationMs <= 0L) return "Video clip '${clip.name}' has no valid source duration."
        if (clip.trimStartMs < 0L || clip.trimEndMs <= clip.trimStartMs || clip.trimEndMs > clip.durationMs) {
            return "Video clip '${clip.name}' has an invalid trim range."
        }
        if (clip.workspaceEffects.size > 16 || clip.workspaceEffects.any { it.enabled && !it.hasValidParameters(clip.durationMs) }) {
            return "Video clip '${clip.name}' has an invalid or unsupported ranged filter; export stopped rather than dropping it."
        }
        if (!clip.speedMultiplier.isFinite() || clip.speedMultiplier !in SpeedCurveMath.MIN_SPEED..SpeedCurveMath.MAX_SPEED) {
            return "Video clip '${clip.name}' has an unsupported playback speed."
        }
        if (clip.speedCurve != SpeedCurve.LINEAR || clip.rampStartSpeed != 1f || clip.rampEndSpeed != 1f) {
            return "Video clip '${clip.name}' uses a legacy speed ramp that project export cannot render."
        }
        if (clip.speedPoints.isNotEmpty() && SpeedCurveMath.sanitize(clip.speedPoints) != clip.speedPoints) {
            return "Video clip '${clip.name}' has an invalid or non-canonical speed curve."
        }
        if (!clip.volume.isFinite() || clip.volume !in 0f..2f) {
            return "Video clip '${clip.name}' has an invalid audio gain."
        }
        backgroundReplaceExportIssue(clip)?.let { return it }
        if (clip.chromaKeySettings?.hasValidChromaParameters() == false) {
            return "Video clip '${clip.name}' has invalid chroma-key parameters."
        }
        if (clip.chromaKeySettings?.enabled == true) {
            return "Video clip '${clip.name}' has unapplied chroma-key settings. Apply the key and wallpaper before exporting."
        }
        if (clip.textOverlays.any { !it.startMs.isValidProjectOverlayTime(it.endMs) }) {
            return "Video clip '${clip.name}' has a caption with an invalid time range."
        }
        if (clip.textOverlays.any { text ->
                val spansCut = (text.animationWindowStartMs != null && text.animationWindowStartMs != text.startMs) ||
                    (text.animationWindowEndMs != null && text.animationWindowEndMs != text.endMs)
                spansCut && (text.keyframes.keyframes.isNotEmpty() || text.maskKeyframes.isNotEmpty())
            }) {
            return "Video clip '${clip.name}' has project-spanning text with manual transform or mask keyframes. " +
                "Continuous manual text-keyframe timing across cuts is not supported; keep this title within one clip or use preset text motion. Nothing was dropped."
        }
        if (clip.stickers.any { !it.startMs.isValidProjectOverlayTime(it.endMs) }) {
            return "Video clip '${clip.name}' has a sticker with an invalid time range."
        }
        if (clip.gpuFilterConfig != GpuFilterConfig() &&
            !OneTapLooks.isValidRenderConfig(clip.gpuFilterConfig)
        ) {
            projectGpuFilterUnsupportedReason(clip.gpuFilterConfig)?.let { reason ->
                return "Video clip '${clip.name}' has $reason"
            }
        }
        if (clip.projectVideoEffectId != null && com.apexstudio.app.data.template.ProjectVideoPresets.effect(clip.projectVideoEffectId) == null) {
            return "Video clip '${clip.name}' has an unknown project-video effect."
        }
        if (clip.videoCrop.sanitized() != clip.videoCrop) {
            return "Video clip '${clip.name}' has an invalid crop edit."
        }
        projectStabilizationUnsupportedReason(clip.stabilization)?.let { reason ->
            return "Video clip '${clip.name}' has $reason"
        }
        clip.faceCropTrack?.let { track ->
            if (!clip.videoCrop.isFullFrame) {
                return "Video clip '${clip.name}' combines a dynamic face-crop track with a static crop; clear one crop before exporting."
            }
            if (track.outputAspectRatio !in 0.1f..10f) {
                return "Video clip '${clip.name}' has a face-crop output aspect ratio outside the safe export range."
            }
        }
        clip.mask?.let { mask ->
            if (!MaskModel.isAvailable(mask.shape)) return "Video clip '${clip.name}' has an unavailable Blur Faces mask."
            if (mask.shape == MaskShape.DRAW && MaskModel.outline(mask.shape, mask.drawPoints).size < 4) {
                return "Video clip '${clip.name}' has invalid pen mask geometry."
            }
        }
        if (!clip.photoEdit.isDefault) return "Video clip '${clip.name}' has photo-only edits."
    }

    if (config.clipTransitions.isNotEmpty()) {
        val clipIndexById = clips.mapIndexed { index, clip -> clip.id to index }.toMap()
        val seenPairs = mutableSetOf<Pair<String, String>>()
        for (transition in config.clipTransitions) {
            val pair = transition.fromClipId to transition.toClipId
            if (!seenPairs.add(pair)) return "Project export found a duplicate transition between adjacent clips."
            val fromIndex = clipIndexById[transition.fromClipId]
            val toIndex = clipIndexById[transition.toClipId]
            if (fromIndex == null || toIndex == null || toIndex != fromIndex + 1) {
                return "Project transition '${transition.id}' does not join adjacent main-track clips."
            }
            if (transition.durationMs !in 1L..10_000L) {
                return "Project transition '${transition.id}' has an invalid duration."
            }
            if (!PackedTransitionGlEffect.supportsTransitionType(transition.type)) {
                return "Project transition '${transition.id}' uses an unsupported transition type '${transition.type}'."
            }
            if (ProjectTransitionTimeline.plannedDurationMs(clips, transition) <= 0L) {
                return "Project transition '${transition.id}' cannot produce a visible overlap with these clips."
            }
        }
    }

    // Adjustment layers export via the segment split (PR-B); combinations the
    // split cannot reproduce exactly stay fail-closed here.
    adjustmentLayerExportUnsupportedReason(clips, config)?.let { return it }

    val supportedResolutions = setOf("720p", "1080p", "1440p", "4k", "2160p")
    val verified8k = config.resolution.equals("8K", ignoreCase = true) &&
        !config.videoEncoderName.isNullOrBlank() &&
        config.videoMimeType in setOf(MimeTypes.VIDEO_H264, MimeTypes.VIDEO_H265)
    if (config.resolution.lowercase() !in supportedResolutions && !verified8k) {
        return "Project export does not support resolution '${config.resolution}'."
    }
    if (config.aspectRatio !in setOf("16:9", "9:16", "1:1")) {
        return "Project export does not support aspect ratio '${config.aspectRatio}'."
    }
    if (config.preserveInputAspectRatio) return "Project export needs one fixed output aspect ratio."
    if (config.fps !in setOf(24, 25, 30, 50, 60)) return "Project export supports 24, 25, 30, 50, or 60 fps."
    if (config.quality.lowercase() !in setOf("low", "medium", "high")) {
        return "Project export does not support quality '${config.quality}'."
    }
    if (config.bitrateMbps !in 0..100) return "Project export has an invalid output bitrate."
    if (!config.volume.isFinite() || config.volume !in 0f..2f) return "Project export has an invalid global audio gain."
    if (!config.pitchSemitones.isFinite() || config.pitchSemitones !in -24f..24f) {
        return "Project export has an invalid global audio pitch."
    }

    // Global LUT, grading, and FX are applied to every item in the project
    // composition. Keep invalid parameters fail-closed instead of silently
    // clamping values differently from the selected-clip export.
    if (!config.filterIntensity.isFinite() || config.filterIntensity !in 0f..1f) {
        return "Project export has an invalid global filter intensity."
    }
    if (!config.fxIntensity.isFinite() || config.fxIntensity !in 0f..1f ||
        !config.fxSpeed.isFinite() || config.fxSpeed !in 0.1f..4f) {
        return "Project export has invalid global FX settings."
    }
    if (config.videoCrop != null || config.faceCropConfig != null || config.cropRect != null) {
        return "Project export does not support a global crop or face reframe."
    }
    if (config.clipSpeed != 1f || config.speedPoints.isNotEmpty()) return "Project export speed must be set on each video clip."
    if (!config.keyframes.isEmpty()) return "Project export does not support global keyframes."
    if (config.arFilterId != null || config.arFilterIntensity != 0f || config.arFilterCustomText.isNotEmpty()) {
        return "Project export does not support AR filters."
    }
    if (config.transitionType != null || config.transitionGlId != null) return "Project export does not support export-wide transitions."
    if (config.textOverlays.isNotEmpty()) return "Project export does not support export-wide captions; attach them to a video clip."
    if (config.stickers.any { !it.isPngSticker() && it.symbolOrUri.isBlank() }) {
        return "Project export has a project sticker without a renderable emoji or asset."
    }
    if (config.stickers.any { !it.startMs.isValidProjectOverlayTime(it.endMs) }) {
        return "Project export has a project sticker with an invalid time range."
    }
    if (config.workspaceEffects.isNotEmpty()) return "Project export does not support export-wide ranged filters; attach them to a video clip."
    if (config.rotationAngle != 0f || config.isFlippedHorizontal || config.isFlippedVertical) {
        return "Project export does not support global rotation or flips."
    }
    if (config.trimStartMs != 0L || config.trimEndMs != 0L) return "Project export trims must be set on each video clip."
    if (config.reverbEnabled || config.echoEnabled || config.bassBoostEnabled) {
        return "Project export does not support global reverb, echo, or bass boost."
    }
    if (config.pipOverlays.isNotEmpty() || config.mask != null) return "Project export does not support PiP or masks."
    if (config.overlayAudioSources.isNotEmpty()) return "Project export does not support timeline audio overlays."
    // musicMixTracks are supported as an explicit postmix after video composition.
    return null
}

/**
 * True only when [uri] resolves to a readable, non-empty freeze-frame file
 * on disk. Freeze frames are always app-private local files written by the
 * extractor (the clip uri is the file's absolute path; a `file://` URI form
 * is also accepted), so anything else — a deleted file, an empty file left
 * by an interrupted write, a non-file URI — fails closed at the export gate
 * instead of failing ungracefully inside Media3.
 *
 * Threading: this performs one stat per freeze clip, synchronously, by
 * design. The gate is a synchronous validation also used for UI blocker
 * text, and the cost is bounded and tiny (no directory listing, no
 * mutation, typically a single-digit number of freeze clips) — unlike the
 * freeze-frame orphan GC, whose listing + deletions were moved to
 * Dispatchers.IO in [com.apexstudio.app.presentation.viewmodel.collectFreezeFrameOrphans].
 * The export itself always runs on Dispatchers.IO (ExportEngine).
 */
internal fun freezeFrameImageFileExists(uri: String): Boolean {
    val path = uri.removePrefix("file://")
    if (path.isBlank() || path.contains("://")) return false
    val file = File(path)
    return file.isFile && file.length() > 0L
}

/** Reject malformed persisted per-clip filter/LUT values instead of dropping them. */
internal fun projectGpuFilterUnsupportedReason(config: GpuFilterConfig): String? {
    fun valid(value: Float, range: ClosedFloatingPointRange<Float>) = value.isFinite() && value in range
    if (!valid(config.filterIntensity, 0f..1f) || !valid(config.stylisticIntensity, 0f..1f) ||
        !valid(config.effectParam, 0f..1f) || !valid(config.brightness, -1f..1f) ||
        !valid(config.contrast, 0f..2f) || !valid(config.saturation, 0f..2f) ||
        !valid(config.temperature, 2000f..8000f) || !valid(config.tint, -100f..100f) ||
        !valid(config.exposure, -2f..2f) || !valid(config.gamma, 0.2f..3f) ||
        !valid(config.highlights, 0f..1f) || !valid(config.shadows, 0f..1f) ||
        !valid(config.vibrance, -1f..1f) || !valid(config.lightness, -1f..1f) ||
        !valid(config.whites, -1f..1f) || !valid(config.blacks, -1f..1f) ||
        !valid(config.hue, -180f..180f) || !valid(config.vignette, 0f..1f) ||
        !valid(config.grain, 0f..1f) || !valid(config.clarity, -1f..1f) ||
        !valid(config.denoise, 0f..1f) || !valid(config.sharpness, 0f..1f) ||
        !valid(config.profileIntensity, 0f..1f) ||
        !valid(config.beauty.skinSmooth, 0f..1f) ||
        !valid(config.beauty.whiten, 0f..1f) ||
        !valid(config.beauty.eyeSharpen, 0f..1f)
    ) return "an invalid per-clip filter/LUT configuration."
    if (config.filterPresetId != null && FilterManifest.presetById(config.filterPresetId) == null) {
        return "an unknown per-clip filter/LUT preset."
    }
    if (config.activeProfileId != null) {
        return "a per-clip GPU color profile that project export cannot render."
    }
    if (config.gamma != 1f) return "per-clip gamma grading that project export cannot render."
    if (config.stylisticEffect !in setOf(
            com.apexstudio.app.data.filter.StylisticEffectType.NONE,
            com.apexstudio.app.data.filter.StylisticEffectType.VIGNETTE,
            com.apexstudio.app.data.filter.StylisticEffectType.SEPIA,
            com.apexstudio.app.data.filter.StylisticEffectType.SHARPEN
        )
    ) return "a GPU-only per-clip stylistic effect that project export cannot render."
    return null
}

/** Reject malformed persisted stabilization values instead of dropping them. */
internal fun projectStabilizationUnsupportedReason(
    settings: com.apexstudio.app.domain.model.StabilizationSettings
): String? {
    if (settings.sanitized() != settings) return "an invalid stabilization edit."
    return null
}

/** Testable snapshot of the filter state attached to each project item. */
internal data class ProjectItemFilterExport(val clipId: String, val config: GpuFilterConfig)

internal fun projectItemFilterExports(clips: List<MediaClip>): List<ProjectItemFilterExport> =
    clips.map { ProjectItemFilterExport(it.id, it.gpuFilterConfig) }

/** Project artwork spans every item; clip artwork is included only for its owning export item. */
internal fun projectDrawingLayersForClipExport(
    layers: List<VideoDrawingLayer>,
    clipId: String
): List<VideoDrawingLayer> = visibleVideoDrawingLayers(layers, clipId).filter { it.strokes.isNotEmpty() }

/** Maps the persisted GPUImage model onto the existing Media3 adjustment shader. */
internal fun GpuFilterConfig.toProjectExportAdjustments(): VideoAdjustments = toVideoAdjustments()

/** Overlay windows are expressed in the clip's output clock, starting at zero after its trim. */
private fun Long.isValidProjectOverlayTime(endMs: Long): Boolean = this >= 0L && endMs >= this

/** Uses the same emoji-to-text representation and size calibration as selected-clip export. */
internal fun projectEmojiStickerAsTextOverlay(sticker: StickerOverlay): TextOverlay = TextOverlay(
    id = sticker.id,
    text = sticker.symbolOrUri,
    x = sticker.x,
    y = sticker.y,
    sizeScale = sticker.sizeScale * com.apexstudio.app.data.stickers.StickerSpriteRenderer.EMOJI_TEXT_SIZE_FACTOR,
    startMs = sticker.startMs,
    endMs = sticker.endMs,
    rotationDeg = sticker.rotationDeg,
    opacity = sticker.opacity,
    keyframes = sticker.keyframes
)

/** Build project-clock sticker effects for composition-level rendering above the assembled V1 video. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun projectStickerExportEffects(
    context: android.content.Context,
    stickers: List<StickerOverlay>,
    aspectRatio: Float
): List<androidx.media3.common.Effect> = buildList {
    stickers.forEach { sticker ->
        if (sticker.isPngSticker()) {
            add(com.apexstudio.app.data.effect.StickerGlEffect(context, sticker, aspectRatio))
        } else {
            add(
                com.apexstudio.app.data.effect.TextOverlayGlEffect(
                    context,
                    projectEmojiStickerAsTextOverlay(sticker),
                    aspectRatio
                )
            )
        }
    }
}

/**
 * Applies the same crop and size to every item, including clips whose input
 * already has the target aspect ratio. Unlike a no-op aspect conversion, this
 * guarantees a single output resolution across the full sequence.
 */
internal class ProjectOutputSizeTransformation(
    private val outputWidth: Int,
    private val outputHeight: Int,
    private val fitMode: VideoFitMode = VideoFitMode.COVER
) : GlMatrixTransformation {
    private var scaleX = 1f
    private var scaleY = 1f

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        if (inputWidth <= 0 || inputHeight <= 0 || outputWidth <= 0 || outputHeight <= 0) {
            scaleX = 1f
            scaleY = 1f
            return Size(outputWidth, outputHeight)
        }
        val inputAspect = inputWidth.toFloat() / inputHeight
        val outputAspect = outputWidth.toFloat() / outputHeight
        val scales = compositionFitScales(inputAspect, outputAspect, fitMode)
        scaleX = scales.first
        scaleY = scales.second
        return Size(outputWidth, outputHeight)
    }

    override fun getGlMatrixArray(presentationTimeUs: Long): FloatArray = floatArrayOf(
        scaleX, 0f, 0f, 0f,
        0f, scaleY, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
    )
}

/** Builds the project export's per-item framing transform from that clip's persisted placement. */
internal fun projectItemOutputSizeTransformation(
    clip: MediaClip,
    outputWidth: Int,
    outputHeight: Int
): ProjectOutputSizeTransformation = ProjectOutputSizeTransformation(
    outputWidth = outputWidth,
    outputHeight = outputHeight,
    fitMode = clip.videoFitMode
)

/** GL normalized-coordinate scales for placing an aspect-ratio source in a fixed output frame. */
internal fun compositionFitScales(
    sourceAspect: Float,
    outputAspect: Float,
    fitMode: VideoFitMode
): Pair<Float, Float> {
    if (!sourceAspect.isFinite() || sourceAspect <= 0f ||
        !outputAspect.isFinite() || outputAspect <= 0f
    ) return 1f to 1f
    val sourceIsWider = sourceAspect > outputAspect
    return when {
        fitMode == VideoFitMode.COVER && sourceIsWider -> sourceAspect / outputAspect to 1f
        fitMode == VideoFitMode.COVER -> 1f to outputAspect / sourceAspect
        sourceIsWider -> 1f to outputAspect / sourceAspect
        else -> sourceAspect / outputAspect to 1f
    }
}
