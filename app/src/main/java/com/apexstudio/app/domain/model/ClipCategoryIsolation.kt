package com.apexstudio.app.domain.model

import java.util.UUID

/** Per-clip colour adjustment fields (isolated from filter, effects, and animation). */
data class ClipColorAdjustments(
    val brightness: Float = 0f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val temperature: Float = 5000f,
    val tint: Float = 0f,
    val exposure: Float = 0f,
    val gamma: Float = 1.0f,
    val highlights: Float = 1.0f,
    val shadows: Float = 0f,
    val vibrance: Float = 0f,
    val lightness: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    val hue: Float = 0f,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val clarity: Float = 0f,
    val denoise: Float = 0f,
    val sharpness: Float = 0f,
    val activeProfileId: String? = null,
    val profileIntensity: Float = 1.0f,
    val beauty: BeautySettings = BeautySettings(),
    val colorMatch: ColorMatchProfile? = null,
    val colorMatchIntensity: Float = 1.0f
)

/** Per-clip filter preset fields (isolated from colour adjustments, effects, and animation). */
data class ClipFilterSelection(
    val filterPresetId: String? = null,
    val filterIntensity: Float = 1.0f
)

/** Per-clip effects fields (isolated from colour adjustments, filter, and animation). */
data class ClipEffectsSelection(
    val stylisticEffect: StylisticEffectType = StylisticEffectType.NONE,
    val stylisticIntensity: Float = 1.0f,
    val effectParam: Float = 0.5f,
    val workspaceEffects: List<WorkspaceEffect> = emptyList(),
    val bodyEffect: BodyEffectSettings = BodyEffectSettings(),
    val projectVideoEffectId: String? = null
)

/** Per-clip animation fields (isolated from colour adjustments, filter, and effects). */
data class ClipAnimationSelection(
    val clipAnimation: ClipAnimationSettings? = null
)

/**
 * Helpers ensuring Colour Adjustments, Filter, Effects, and Animation stay strictly
 * isolated per clip: editing or clearing one category never resets the others, and
 * split/duplicate produces an independent deep clone.
 */
object ClipCategoryIsolation {

    fun readColorAdjustments(clip: MediaClip): ClipColorAdjustments = clip.gpuFilterConfig.let { cfg ->
        ClipColorAdjustments(
            brightness = cfg.brightness,
            contrast = cfg.contrast,
            saturation = cfg.saturation,
            temperature = cfg.temperature,
            tint = cfg.tint,
            exposure = cfg.exposure,
            gamma = cfg.gamma,
            highlights = cfg.highlights,
            shadows = cfg.shadows,
            vibrance = cfg.vibrance,
            lightness = cfg.lightness,
            whites = cfg.whites,
            blacks = cfg.blacks,
            hue = cfg.hue,
            vignette = cfg.vignette,
            grain = cfg.grain,
            clarity = cfg.clarity,
            denoise = cfg.denoise,
            sharpness = cfg.sharpness,
            activeProfileId = cfg.activeProfileId,
            profileIntensity = cfg.profileIntensity,
            beauty = cfg.beauty.copy(),
            colorMatch = cfg.colorMatch?.copy(),
            colorMatchIntensity = cfg.colorMatchIntensity
        )
    }

    fun writeColorAdjustments(clip: MediaClip, color: ClipColorAdjustments): MediaClip =
        clip.copy(
            gpuFilterConfig = clip.gpuFilterConfig.copy(
                brightness = color.brightness,
                contrast = color.contrast,
                saturation = color.saturation,
                temperature = color.temperature,
                tint = color.tint,
                exposure = color.exposure,
                gamma = color.gamma,
                highlights = color.highlights,
                shadows = color.shadows,
                vibrance = color.vibrance,
                lightness = color.lightness,
                whites = color.whites,
                blacks = color.blacks,
                hue = color.hue,
                vignette = color.vignette,
                grain = color.grain,
                clarity = color.clarity,
                denoise = color.denoise,
                sharpness = color.sharpness,
                activeProfileId = color.activeProfileId,
                profileIntensity = color.profileIntensity,
                beauty = color.beauty.copy(),
                colorMatch = color.colorMatch?.copy(),
                colorMatchIntensity = color.colorMatchIntensity
            )
        )

    fun clearColorAdjustments(clip: MediaClip): MediaClip =
        writeColorAdjustments(clip, ClipColorAdjustments())

    fun readFilter(clip: MediaClip): ClipFilterSelection = ClipFilterSelection(
        filterPresetId = clip.gpuFilterConfig.filterPresetId,
        filterIntensity = clip.gpuFilterConfig.filterIntensity
    )

    fun writeFilter(clip: MediaClip, filter: ClipFilterSelection): MediaClip =
        clip.copy(
            gpuFilterConfig = clip.gpuFilterConfig.copy(
                filterPresetId = filter.filterPresetId,
                filterIntensity = filter.filterIntensity
            )
        )

    fun clearFilter(clip: MediaClip): MediaClip =
        writeFilter(clip, ClipFilterSelection())

    fun readEffects(clip: MediaClip): ClipEffectsSelection = ClipEffectsSelection(
        stylisticEffect = clip.gpuFilterConfig.stylisticEffect,
        stylisticIntensity = clip.gpuFilterConfig.stylisticIntensity,
        effectParam = clip.gpuFilterConfig.effectParam,
        workspaceEffects = clip.workspaceEffects.map { it.copy() },
        bodyEffect = clip.bodyEffect.copy(),
        projectVideoEffectId = clip.projectVideoEffectId
    )

    fun writeEffects(clip: MediaClip, effects: ClipEffectsSelection): MediaClip =
        clip.copy(
            gpuFilterConfig = clip.gpuFilterConfig.copy(
                stylisticEffect = effects.stylisticEffect,
                stylisticIntensity = effects.stylisticIntensity,
                effectParam = effects.effectParam
            ),
            workspaceEffects = effects.workspaceEffects.map { it.copy() },
            bodyEffect = effects.bodyEffect.copy(),
            projectVideoEffectId = effects.projectVideoEffectId
        )

    fun clearEffects(clip: MediaClip): MediaClip =
        writeEffects(clip, ClipEffectsSelection())

    fun readAnimation(clip: MediaClip): ClipAnimationSelection = ClipAnimationSelection(
        clipAnimation = clip.clipAnimation?.copy()
    )

    fun writeAnimation(clip: MediaClip, animation: ClipAnimationSelection): MediaClip =
        clip.copy(clipAnimation = animation.clipAnimation?.copy())

    fun clearAnimation(clip: MediaClip): MediaClip =
        writeAnimation(clip, ClipAnimationSelection())

    /**
     * Deep-clones a clip for split/duplicate so the branched clip owns independent
     * filter, colour, effects, animation, keyframes, text overlays, and stickers.
     * Note: [WorkspaceEffect.id] is a preset identifier and MUST be preserved as-is.
     */
    fun deepCloneForBranch(clip: MediaClip, newId: String): MediaClip {
        val clonedGpu = clip.gpuFilterConfig.copy(
            beauty = clip.gpuFilterConfig.beauty.copy(),
            colorMatch = clip.gpuFilterConfig.colorMatch?.copy()
        )
        val clonedKeyframes = KeyframeTrack(
            clip.keyframes.keyframes.map { it.copy(id = UUID.randomUUID().toString()) }
        )
        val clonedOverlays = clip.textOverlays.map { ov ->
            ov.copy(
                id = UUID.randomUUID().toString(),
                projectTextLayerId = null,
                keyframes = KeyframeTrack(ov.keyframes.keyframes.map { it.copy(id = UUID.randomUUID().toString()) }),
                mask = ov.mask?.copy(),
                maskKeyframes = ov.maskKeyframes.map { it.copy(id = UUID.randomUUID().toString()) },
                captionWords = ov.captionWords.map { it.copy() }
            )
        }
        val clonedStickers = clip.stickers.map { st ->
            st.copy(
                id = UUID.randomUUID().toString(),
                keyframes = KeyframeTrack(st.keyframes.keyframes.map { it.copy(id = UUID.randomUUID().toString()) })
            )
        }
        return clip.copy(
            id = newId, groupId = null,
            speedPoints = clip.speedPoints.map { it.copy() },
            backgroundReplace = clip.backgroundReplace?.copy(),
            backgroundRemoval = clip.backgroundRemoval.copy(),
            bodyEffect = clip.bodyEffect.copy(),
            keyframes = clonedKeyframes,
            clipAnimation = clip.clipAnimation?.copy(),
            textOverlays = clonedOverlays,
            stickers = clonedStickers,
            gpuFilterConfig = clonedGpu,
            chromaKeySettings = clip.chromaKeySettings?.copy(),
            videoCrop = clip.videoCrop.copy(),
            photoEdit = clip.photoEdit.copy(),
            mask = clip.mask?.copy(),
            workspaceEffects = clip.workspaceEffects.map { it.copy() },
            stabilization = clip.stabilization.copy(),
            pinSway = clip.pinSway.copy(),
            sliceReveal = clip.sliceReveal.copy(),
            manualCutout = clip.manualCutout?.copy()
        )
    }
}
