package com.apexstudio.app.domain.model

import kotlinx.serialization.Serializable

/**
 * A user-created Colour Match look: the LAB colour statistics of a
 * reference (gallery image or a project clip frame) plus the statistics
 * of the clip it was applied to at apply time.
 *
 * The grade is a plain mean/std transfer in CIELAB space, so it is fully
 * deterministic and needs no third-party assets. Preview and export both
 * read this profile through [VideoAdjustments] -> AdjustmentsGlEffect.
 *
 * All arrays are 3-element [L, a, b] lists. Defaults are neutral so an
 * old saved project that has no `colorMatch` key keeps loading.
 */
@Serializable
data class ColorMatchProfile(
    val id: String = "",
    val name: String = "Colour match",
    /** Short description of where the reference came from (image name / clip name). */
    val referenceLabel: String = "",
    /** LAB mean of the graded clip when the match was built. */
    val sourceMean: List<Float> = listOf(50f, 0f, 0f),
    /** LAB standard deviation of the graded clip when the match was built. */
    val sourceStd: List<Float> = listOf(20f, 0f, 0f),
    /** LAB mean of the reference. */
    val referenceMean: List<Float> = listOf(50f, 0f, 0f),
    /** LAB standard deviation of the reference. */
    val referenceStd: List<Float> = listOf(20f, 0f, 0f),
    /** 0..1 skin guard strength. 1 = full guard (default), 0 = off. */
    val skinProtect: Float = 1f,
    /** Representative reference colours as ARGB ints, for panel swatches. */
    val swatches: List<Int> = emptyList(),
    val createdAtMs: Long = 0L
) {
    /** True when the profile has usable statistics for a transfer. */
    val isUsable: Boolean
        get() = sourceMean.size == 3 && sourceStd.size == 3 &&
            referenceMean.size == 3 && referenceStd.size == 3

    /** Copy with clamped values so a hand-edited or legacy profile cannot break the shader. */
    fun sanitized(): ColorMatchProfile {
        fun triple(values: List<Float>, fallback: Float): List<Float> {
            val padded = (values + List(3) { fallback }).take(3)
            return padded.map { if (it.isFinite()) it else fallback }
        }
        val srcMean = triple(sourceMean, 50f).map { it.coerceIn(-100f, 100f) }
        val srcStd = triple(sourceStd, 20f).map { it.coerceIn(0.75f, 120f) }
        val refMean = triple(referenceMean, 50f).map { it.coerceIn(-100f, 100f) }
        val refStd = triple(referenceStd, 20f).map { it.coerceIn(0.75f, 120f) }
        return copy(
            name = name.ifBlank { "Colour match" },
            sourceMean = srcMean,
            sourceStd = srcStd,
            referenceMean = refMean,
            referenceStd = refStd,
            skinProtect = if (skinProtect.isFinite()) skinProtect.coerceIn(0f, 1f) else 1f,
            swatches = swatches.take(8)
        )
    }
}
