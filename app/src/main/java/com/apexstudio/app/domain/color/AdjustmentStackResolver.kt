package com.apexstudio.app.domain.color

import com.apexstudio.app.domain.model.AdjustmentLayerClip
import com.apexstudio.app.domain.model.Project

/**
 * Single source of truth for adjustment-layer resolution. Pure Kotlin (no
 * Android/Media3 imports) so preview, export, and JVM tests all consume the
 * exact same logic.
 *
 * Pixel order (final, also documented on `AdjustmentLayerClip`):
 * 1. Per-clip grade (`MediaClip.gpuFilterConfig`, clip LUT) — applied at
 *    source/clip render, outside this resolver.
 * 2. Adjustment layers, bottom -> top: list order in
 *    [Project.adjustmentLayers] (index 0 first, topmost last).
 * 3. Project-wide grade ([Project.videoAdjustments] /
 *    [Project.manualLutOverride] / [Project.colorStudioGrade]) — last.
 *
 * Grades are NEVER merged into one another: LUTs, hue rotations and contrast
 * curves are non-commutative, so resolution returns an ordered stack of
 * descriptors and callers expand it with the existing effect builders.
 *
 * Legacy invariant: when [ResolvedGradeStack.isLegacyPath] is true (no
 * layers, or every layer disabled/hidden/gradeless), callers must behave
 * byte-identically to the pre-feature code paths.
 */
object AdjustmentStackResolver {

    /** One entry of a resolved grade stack, in application order. */
    sealed interface GradeDescriptor {
        /** A single adjustment layer's grade (LUT + adjustments + Color Studio grade). */
        data class LayerGrade(val layer: AdjustmentLayerClip) : GradeDescriptor

        /** The project-wide grade; always the final descriptor when present. */
        object ProjectWideGrade : GradeDescriptor
    }

    data class ResolvedGradeStack(
        /** Active layers in application order (bottom-most first, topmost last). */
        val activeLayers: List<AdjustmentLayerClip>,
        /** True iff the project carries a project-wide grade slot (always true today; kept explicit for callers). */
        val hasProjectWideGrade: Boolean,
        /** True iff no layer contributes — callers take the exact legacy path. */
        val isLegacyPath: Boolean
    ) {
        /** Ordered descriptors: layers bottom -> top, project-wide grade last. */
        val descriptors: List<GradeDescriptor>
            get() = buildList {
                activeLayers.forEach { add(GradeDescriptor.LayerGrade(it)) }
                if (hasProjectWideGrade) add(GradeDescriptor.ProjectWideGrade)
            }

        /** Stable cache key for preview stack caching: active layer ids in order. */
        val stackKey: String
            get() = activeLayers.joinToString(separator = ",") { it.id }
    }

    /**
     * Layers that can ever contribute: enabled, not hidden, positive duration,
     * and carrying at least one grade component.
     */
    fun contributingLayers(project: Project): List<AdjustmentLayerClip> =
        project.adjustmentLayers.filter { layer ->
            layer.enabled &&
                layer.id !in project.hiddenAdjustmentLayers &&
                layer.durationMs > 0L &&
                layer.hasGrade
        }

    /** A layer is active at [tMs] iff `tMs in [offset, offset + duration)` (half-open). */
    fun isActiveAt(layer: AdjustmentLayerClip, tMs: Long): Boolean =
        tMs >= layer.timelineOffsetMs && tMs < layer.endMs

    /** Resolve the grade stack at project-timeline time [tMs]. Stateless. */
    fun resolve(project: Project, tMs: Long): ResolvedGradeStack {
        val active = contributingLayers(project).filter { isActiveAt(it, tMs) }
        return ResolvedGradeStack(
            activeLayers = active,
            hasProjectWideGrade = true,
            isLegacyPath = active.isEmpty()
        )
    }

    /** True iff any layer is active at any point of the timeline (used by the export gate). */
    fun hasActiveLayers(project: Project): Boolean = contributingLayers(project).isNotEmpty()

    /**
     * Sorted, de-duplicated cut points for segment-split export and preview
     * pre-warming: `0`, [totalDurationMs], and every contributing layer's
     * start/end clamped into `[0, totalDurationMs]`. With no contributing
     * layers this collapses to `[0, totalDurationMs]` — the legacy single
     * segment.
     */
    fun segmentBoundaries(project: Project, totalDurationMs: Long): List<Long> {
        val total = totalDurationMs.coerceAtLeast(0L)
        val cuts = sortedSetOf(0L, total)
        contributingLayers(project).forEach { layer ->
            cuts.add(layer.timelineOffsetMs.coerceIn(0L, total))
            cuts.add(layer.endMs.coerceIn(0L, total))
        }
        return cuts.toList()
    }
}
