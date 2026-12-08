package com.apexstudio.app.domain.model

import kotlinx.serialization.Serializable

/**
 * A clip-like grade layer on the dedicated adjustment lane above the video
 * tracks. It has no media source: within `[timelineOffsetMs, timelineOffsetMs
 * + durationMs)` (half-open, project-timeline time) it applies its own LUT +
 * [VideoAdjustments] + selective HSL + [ColorStudioGrade] to the composited
 * video below it.
 *
 * Pixel order (see `domain/color/AdjustmentStackResolver`):
 * 1. Per-clip grade (`MediaClip.gpuFilterConfig`, clip LUT).
 * 2. Adjustment layers, bottom -> top (list order in
 *    [Project.adjustmentLayers]; index 0 is the bottom of the stack, the last
 *    index is topmost and is applied last).
 * 3. Project-wide grade (`Project.videoAdjustments` /
 *    [Project.manualLutOverride] / [Project.colorStudioGrade]) — last, so a
 *    project with no layers renders exactly as before this feature existed.
 *
 * List order in [Project.adjustmentLayers] IS the stacking order; there is no
 * separate order field. Reordering a layer = reordering the list.
 */
@Serializable
data class AdjustmentLayerClip(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String = "Adjustment",
    val timelineOffsetMs: Long = 0L,
    val durationMs: Long = 5_000L,
    /** Per-layer LUT; semantics identical to [Project.manualLutOverride]. Null = no LUT. */
    val lut: ProjectLutSettings? = null,
    /** Per-layer adjustments (includes selective HSL); defaults are neutral. */
    val adjustments: VideoAdjustments = VideoAdjustments(),
    /** Per-layer Color Studio grade; null = no Color Studio grade on this layer. */
    val colorStudioGrade: ColorStudioGrade? = null,
    val enabled: Boolean = true
) {
    /**
     * Exclusive end of the active range in project-timeline time. Saturates
     * to [Long.MAX_VALUE] on overflow so a huge offset + duration can never
     * wrap negative and invert the half-open interval check.
     */
    val endMs: Long
        get() {
            val end = timelineOffsetMs + durationMs
            return if (durationMs > 0L && end < timelineOffsetMs) Long.MAX_VALUE else end
        }

    /** True when this layer carries any grade at all (LUT, adjustments, or Color Studio grade). */
    val hasGrade: Boolean
        get() = lut?.filterId != null || !adjustments.isDefault || colorStudioGrade != null
}
