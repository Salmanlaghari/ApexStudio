package com.apexstudio.app.data.color

import android.content.Context
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import com.apexstudio.app.data.adjust.AdjustmentsGlEffect
import com.apexstudio.app.data.filter.FilterManifest
import com.apexstudio.app.data.filter.LutFilterGlEffect
import com.apexstudio.app.domain.color.AdjustmentStackResolver
import com.apexstudio.app.domain.model.AdjustmentLayerClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.VideoAdjustments
import java.util.concurrent.CancellationException

/** Media3 stages for the project timeline grade: the shared 3D LUT, then spatial sharpness. */
@OptIn(UnstableApi::class)
internal fun createColorStudioVideoEffects(
    context: Context,
    grade: ColorStudioGrade
): List<Effect> {
    require(grade.hasValidRenderParameters()) { "Color adjustment values are outside the supported range." }
    return buildList {
        add(LutFilterGlEffect(context, preset = null, preloaded = grade.toLutTexture()))
        if (grade.sharpness > 0f) {
            add(AdjustmentsGlEffect(adjustments = VideoAdjustments(sharpness = grade.sharpness)))
        }
    }
}

/** Invalid grades and construction failures are reported to the editor and fall back safely for preview. */
internal fun <EffectT> safeProjectColorStudioPreviewEffects(
    grade: ColorStudioGrade,
    createEffects: () -> List<EffectT>,
    onInvalidGrade: (IllegalArgumentException) -> Unit,
    onFailure: (Exception) -> Unit
): List<EffectT> {
    if (!grade.hasValidRenderParameters()) {
        onInvalidGrade(IllegalArgumentException("Persisted Color Studio grade is invalid; preview was skipped."))
        return emptyList()
    }
    return try {
        createEffects()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        onFailure(failure)
        emptyList()
    }
}

/**
 * Effects for ONE adjustment layer, in the layer's internal order: LUT, then
 * [VideoAdjustments] (including selective HSL), then its Color Studio grade.
 * Built from the same builders as the project-wide grade so a layer and the
 * project grade with identical settings produce identical pixels.
 *
 * The layer LUT resolves through [FilterManifest] (bundled presets). Custom
 * imported LUTs are resolved by the editor state on the project-wide path; a
 * layer referencing an unknown preset id contributes no LUT stage.
 */
@OptIn(UnstableApi::class)
internal fun createAdjustmentLayerVideoEffects(
    context: Context,
    layer: AdjustmentLayerClip
): List<Effect> = buildList {
    layer.lut?.filterId
        ?.let { filterId -> FilterManifest.presetById(filterId) }
        ?.let { preset ->
            add(LutFilterGlEffect(context, preset, layer.lut?.intensity?.coerceIn(0f, 1f) ?: 1f))
        }
    if (!layer.adjustments.isDefault) {
        add(AdjustmentsGlEffect(adjustments = layer.adjustments))
    }
    layer.colorStudioGrade?.let { grade ->
        addAll(createColorStudioVideoEffects(context, grade))
    }
}

/**
 * The full ordered grade stack at project-timeline time [tMs]: adjustment
 * layers bottom -> top (via [AdjustmentStackResolver], the single source of
 * truth shared with preview), then the project-wide Color Studio grade last.
 *
 * Legacy invariant: when the resolver reports the legacy path (no active
 * layers), this returns exactly what the pre-existing call sites produced —
 * the project-wide grade effects and nothing else.
 *
 * Note: the project-wide LUT and [VideoAdjustments] stages are NOT part of
 * this bridge (they are separate stages in the preview/export pipelines);
 * only the project-wide Color Studio grade is appended here, mirroring the
 * existing call sites of [createColorStudioVideoEffects].
 */
@OptIn(UnstableApi::class)
internal fun createAdjustmentStackVideoEffects(
    context: Context,
    project: Project,
    tMs: Long
): List<Effect> {
    val stack = AdjustmentStackResolver.resolve(project, tMs)
    if (stack.isLegacyPath) {
        return project.colorStudioGrade?.let { createColorStudioVideoEffects(context, it) }
            ?: emptyList()
    }
    return buildList {
        stack.activeLayers.forEach { layer ->
            addAll(createAdjustmentLayerVideoEffects(context, layer))
        }
        project.colorStudioGrade?.let { grade ->
            addAll(createColorStudioVideoEffects(context, grade))
        }
    }
}
