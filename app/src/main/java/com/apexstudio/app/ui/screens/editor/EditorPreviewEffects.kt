package com.apexstudio.app.ui.screens.editor

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.media3.common.Effect
import com.apexstudio.app.data.filter.FilterManifest
import com.apexstudio.app.domain.model.AnimatedTransform
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.StylisticEffectType
import com.apexstudio.app.domain.model.toVideoAdjustments

/** Effects built from the editor's active LUT, adjustments, FX and keyframe state. */
internal val LocalEditorPreviewEffects = staticCompositionLocalOf<List<Effect>> { emptyList() }

/** Keep crop/preset/workspace stages ahead of the export-parity editor grade stages. */
internal fun mergeEditorPreviewEffects(
    geometryAndWorkspaceEffects: List<Effect>,
    editorGradeEffects: List<Effect>,
): List<Effect> = geometryAndWorkspaceEffects + editorGradeEffects

/** Compose grading remains the photo path and the explicit video A/B compare fallback. */
internal fun shouldRenderComposeGrade(isPhotoClip: Boolean, lutCompareMode: Boolean): Boolean =
    isPhotoClip || lutCompareMode

/** Video FX are processed by Media3; photos retain their Compose FX path. */
internal fun shouldRenderComposeFx(isPhotoClip: Boolean): Boolean = isPhotoClip

/** GPU filter configs use Media3 only when every active operation is export-parity supported. */
internal fun gpuFilterConfigUsesMedia3(config: GpuFilterConfig): Boolean {
    val presetSupported = config.filterPresetId == null || FilterManifest.presetById(config.filterPresetId) != null
    val stylisticSupported = config.stylisticEffect in setOf(
        StylisticEffectType.NONE,
        StylisticEffectType.VIGNETTE,
        StylisticEffectType.SEPIA,
        StylisticEffectType.SHARPEN,
    )
    return presetSupported && config.activeProfileId == null && config.gamma == 1f && stylisticSupported
}

/**
 * Intensity and beauty slider values are per-frame uniforms; changing
 * them must not rebuild the decoder/GL graph. Beauty is normalized to
 * an on/off marker: the effect node appears when any beauty slider
 * leaves zero and disappears when all return to zero, while the
 * values themselves flow through the live settings provider
 * (Prince, 14 Dec 2026: Glow/Lips/Teeth/Warmth drags reinstalled the
 * chain per tick and never showed live).
 */
internal fun gpuFilterConfigPreviewKey(config: GpuFilterConfig): GpuFilterConfig =
    config.copy(
        filterIntensity = 0f,
        beauty = if (config.beauty.isDefault) {
            com.apexstudio.app.domain.model.BeautySettings()
        } else {
            com.apexstudio.app.domain.model.BeautySettings(skinSmooth = 1f)
        }
    )

/**
 * Structural shape of the per-clip grade chain (Prince, 19 Dec 2026:
 * "yeh apply nahi ho rahe, live preview nahi dikh raha").
 *
 * [gpuFilterConfigPreviewKey] contains every slider value, so using
 * it as the effect-list / reinstall key rebuilt the whole GL chain
 * (paused: stop/seek/prepare) on EVERY slider tick — continuous
 * drags cancelled the reinstall repeatedly and the preview never
 * moved. Slider values are live uniforms now (providers reading an
 * AtomicReference, the adjustments/beauty pattern); the chain only
 * rebuilds when a stage appears/disappears or the look identity
 * changes, which is exactly what this key captures.
 */
internal fun gpuFilterConfigStructuralKey(config: GpuFilterConfig): List<Any?> = listOf(
    config.filterPresetId,
    config.activeProfileId,
    config.stylisticEffect,
    config.gamma == 1f,
    !config.toVideoAdjustments().isDefault,
    !config.beauty.isDefault,
    config.isDefault
)

/** Keep the legacy visual fallback for photos, A/B compare, and GPU-only profile/shader modes. */
internal fun shouldRenderComposeGpuFilter(
    isPhotoClip: Boolean,
    compareMode: Boolean,
    config: GpuFilterConfig,
): Boolean = isPhotoClip || compareMode || !gpuFilterConfigUsesMedia3(config)

/** Video keyframes render in Media3; still images retain their Compose transform. */
internal fun composeTransformForPreview(
    isPhotoClip: Boolean,
    animatedTransform: AnimatedTransform,
): AnimatedTransform = if (isPhotoClip) animatedTransform else AnimatedTransform.Identity

/** Live decoded geometry wins; a persisted source ratio prevents a new portrait project flashing landscape. */
internal fun editorPreviewStageAspectRatio(
    sourceAspectRatio: Float?,
    projectAspectRatio: Float?,
    fallbackAspectRatio: Float,
): Float = sourceAspectRatio?.takeIf { it.isFinite() && it in 0.1f..10f }
    ?: projectAspectRatio?.takeIf { it.isFinite() && it in 0.1f..10f }
    ?: fallbackAspectRatio.takeIf { it.isFinite() && it in 0.1f..10f }
    ?: LOCKED_EDITOR_PREVIEW_ASPECT

/** Backwards-compatible two-argument helper for callers without persisted project metadata. */
internal fun editorPreviewStageAspectRatio(sourceAspectRatio: Float?, fallbackAspectRatio: Float): Float =
    editorPreviewStageAspectRatio(
        sourceAspectRatio = sourceAspectRatio,
        projectAspectRatio = null,
        fallbackAspectRatio = fallbackAspectRatio
    )

/** Select the denser mobile editor shell only for a clearly horizontal project composition. */
internal fun usesHorizontalProjectLayout(aspectRatio: Float?): Boolean =
    aspectRatio?.takeIf { it.isFinite() && it in 0.1f..10f }?.let { it > 1.1f } == true

/** Keep the phone preview usable above the adaptive workspace's scrollable timeline pane. */
internal const val MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP = 180f

/**
 * Use the preview pane's allocated height directly. The legacy [reservedHeight] argument stays
 * for call compatibility, but subtracting dynamic timeline rows here double-counts the sibling
 * timeline pane and collapses landscape previews on multilayer projects.
 */
@Suppress("UNUSED_PARAMETER")
internal fun previewStageHeightBudget(availableHeight: Float, reservedHeight: Float): Float {
    if (availableHeight.isNaN() || availableHeight <= 0f) return 0f
    if (availableHeight == Float.POSITIVE_INFINITY) return MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP
    return availableHeight.coerceAtLeast(MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP)
}

/**
 * Stage size fitted inside the allocated preview area with breathing
 * room on every side, so the frame never touches the header above or
 * the transport/timeline chrome below (Prince, 11 Dec 2026: the 9:16
 * preview stretched up to the Export row). Insets are total dp
 * reserved horizontally/vertically; fullscreen passes zero.
 */
internal fun containedPreviewStageSize(
    maxWidth: Float,
    maxHeight: Float,
    aspectRatio: Float?,
    horizontalInset: Float,
    verticalInset: Float,
): PreviewStageSize? {
    val availableWidth = (maxWidth - horizontalInset.coerceAtLeast(0f)).coerceAtLeast(1f)
    // The margin never eats the stable minimum preview height: on a
    // short landscape pane the stage keeps its 180dp floor and the
    // inset yields instead.
    val availableHeight = (maxHeight - verticalInset.coerceAtLeast(0f))
        .coerceAtLeast(minOf(maxHeight, MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP))
        .coerceAtLeast(1f)
    val contained = fittedPreviewStageSize(availableWidth, availableHeight, aspectRatio)
    // The margin also yields when it would shrink the stage below
    // the stable minimum height through the aspect ratio (a 320dp
    // wide landscape pane: insetting the width drops a 16:9 stage
    // from 180dp to 167dp tall).
    if (contained != null &&
        contained.height < MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP &&
        maxHeight >= MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP
    ) {
        return fittedPreviewStageSize(maxWidth, maxHeight, aspectRatio) ?: contained
    }
    return contained
}

/** Pixel-independent size of a source-ratio preview stage fitted inside the available phone viewport. */
internal data class PreviewStageSize(val width: Float, val height: Float)

internal fun fittedPreviewStageSize(
    maxWidth: Float,
    maxHeight: Float,
    aspectRatio: Float?,
): PreviewStageSize? {
    if (!maxWidth.isFinite() || !maxHeight.isFinite() || maxWidth <= 0f || maxHeight <= 0f) return null
    val aspect = aspectRatio?.takeIf { it.isFinite() && it in 0.1f..10f } ?: return null
    return if (maxWidth / maxHeight > aspect) {
        PreviewStageSize(maxHeight * aspect, maxHeight)
    } else {
        PreviewStageSize(maxWidth, maxWidth / aspect)
    }
}
