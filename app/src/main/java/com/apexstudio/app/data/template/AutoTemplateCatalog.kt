package com.apexstudio.app.data.template

import com.apexstudio.app.data.animation.ClipAnimationPresets
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * TikTok-style auto-templates.
 *
 * Honest limits:
 * - Slot-duration cutting only. The planner cuts the user's source video sequentially into slots
 *   using each slot's [outputDurationMs] and [speed]; there is NO beat detection or audio analysis.
 * - The slot pattern repeats until the source video is exhausted.
 * - For long videos, [AutoTemplatePlanner.slotScale] scales slot durations up so the number of
 *   planned clips stays bounded (roughly <= 72 clips per cycle).
 * - Output duration of a planned clip follows the real engine formula:
 *   (sourceSpanMs / speed).toLong() coerced to at least 1 when span > 0.
 */
data class AutoTemplateSlot(
    val outputDurationMs: Long,
    val speed: Float,
    val effectId: String? = null,
    val effectIntensity: Float = 0.85f,
    val animationComboId: String? = null,
    val animationInId: String? = null,
    val transitionToNextType: String? = null,
    val transitionDurationMs: Long = 400L
) {
    init {
        require(outputDurationMs >= 200) { "outputDurationMs must be >= 200" }
        require(speed in 0.25f..4f) { "speed must be in 0.25f..4f" }
        require(effectIntensity in 0f..1f) { "effectIntensity must be in 0f..1f" }
        require(transitionDurationMs in 100L..2000L) { "transitionDurationMs must be in 100..2000" }
        require((animationComboId == null) || (animationInId == null)) {
            "at most one of animationComboId/animationInId non-null"
        }
    }
}

data class AutoTemplate(
    val id: String,
    val name: String,
    val description: String,
    val accentArgb: Long,
    val slots: List<AutoTemplateSlot>
) {
    init {
        require(slots.isNotEmpty()) { "slots must not be empty" }
        require(id.isNotBlank()) { "id must not be blank" }
        require(name.isNotBlank()) { "name must not be blank" }
    }

    val cycleOutputMs: Long = slots.sumOf { it.outputDurationMs }
}

data class AutoTemplateSource(
    val clipId: String,
    val trimStartMs: Long,
    val trimEndMs: Long
) {
    val spanMs: Long get() = (trimEndMs - trimStartMs).coerceAtLeast(0)
}

data class PlannedAutoClip(
    val sourceClipId: String,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val speed: Float,
    val effectId: String?,
    val effectIntensity: Float,
    val animationComboId: String?,
    val animationInId: String?,
    val transitionToNextType: String?,
    val transitionDurationMs: Long,
    val slotIndex: Int
) {
    val sourceSpanMs: Long get() = (trimEndMs - trimStartMs).coerceAtLeast(0)

    /**
     * Engine output duration: (sourceSpanMs / speed).toLong(), coerced to at least 1 when span > 0.
     */
    val outputDurationMs: Long get() = if (sourceSpanMs > 0) {
        (sourceSpanMs.toDouble() / speed.toDouble()).toLong().coerceAtLeast(1)
    } else 0L
}

data class AutoTemplatePlan(
    val templateId: String,
    val clips: List<PlannedAutoClip>,
    val totalOutputMs: Long,
    val slotScale: Int
)

object AutoTemplateCatalog {
    val templates: List<AutoTemplate> = listOf(
        AutoTemplate(
            id = "auto_slomo_blur",
            name = "Slomo + Blur",
            description = "Slow-motion cuts with a soft blur look.",
            accentArgb = 0xFF7C4DFF,
            slots = listOf(
                AutoTemplateSlot(
                    1200, 0.5f, WorkspaceEffectPresets.BACKGROUND_BLUR, 0.8f,
                    animationInId = "BLUR_IN", transitionToNextType = "cross_blur", transitionDurationMs = 400
                ),
                AutoTemplateSlot(
                    800, 1.0f, WorkspaceEffectPresets.DREAMY_GLOW, 0.7f,
                    transitionToNextType = "cross_blur", transitionDurationMs = 400
                ),
                AutoTemplateSlot(
                    1200, 0.5f, WorkspaceEffectPresets.BACKGROUND_BLUR, 0.8f,
                    animationInId = "BLUR_IN", transitionToNextType = "cross_blur", transitionDurationMs = 400
                ),
                AutoTemplateSlot(
                    800, 1.25f, WorkspaceEffectPresets.FILTER_CRISP, 0.6f,
                    transitionToNextType = "cross_blur", transitionDurationMs = 400
                )
            )
        ),
        AutoTemplate(
            id = "auto_beat_cuts",
            name = "Beat Cuts",
            description = "Fast fixed 0.5s cuts. No music beat detection.",
            accentArgb = 0xFFFF4081,
            slots = listOf(
                AutoTemplateSlot(500, 1.0f, WorkspaceEffectPresets.VFX_CHROMATIC_SPLIT, 0.8f, transitionToNextType = "glitch", transitionDurationMs = 200),
                AutoTemplateSlot(500, 1.0f, WorkspaceEffectPresets.VFX_SCAN_GLITCH, 0.7f, transitionToNextType = "glitch", transitionDurationMs = 200),
                AutoTemplateSlot(500, 1.0f, WorkspaceEffectPresets.VFX_CHROMATIC_SPLIT, 0.8f, transitionToNextType = "glitch", transitionDurationMs = 200),
                AutoTemplateSlot(500, 1.0f, WorkspaceEffectPresets.VFX_SCAN_GLITCH, 0.7f, transitionToNextType = "flash", transitionDurationMs = 200),
                AutoTemplateSlot(500, 1.0f, WorkspaceEffectPresets.VFX_CHROMATIC_SPLIT, 0.8f, transitionToNextType = "glitch", transitionDurationMs = 200),
                AutoTemplateSlot(500, 1.0f, WorkspaceEffectPresets.VFX_SCAN_GLITCH, 0.7f, transitionToNextType = "glitch", transitionDurationMs = 200),
                AutoTemplateSlot(500, 1.0f, WorkspaceEffectPresets.VFX_CHROMATIC_SPLIT, 0.8f, transitionToNextType = "glitch", transitionDurationMs = 200),
                AutoTemplateSlot(500, 1.0f, WorkspaceEffectPresets.VFX_SCAN_GLITCH, 0.7f, transitionToNextType = "glitch", transitionDurationMs = 200)
            )
        ),
        AutoTemplate(
            id = "auto_zoom_pulse",
            name = "Zoom Pulse",
            description = "Pulsing zoom on every cut.",
            accentArgb = 0xFF00E5FF,
            slots = List(4) {
                AutoTemplateSlot(
                    900, 1.0f, WorkspaceEffectPresets.HEARTBEAT, 0.6f,
                    animationComboId = ClipAnimationPresets.COMBO_PULSE_LOOP,
                    transitionToNextType = "zoom_blur", transitionDurationMs = 300
                )
            }
        ),
        AutoTemplate(
            id = "auto_fade_story",
            name = "Fade Story",
            description = "Gentle fades for story videos.",
            accentArgb = 0xFFFFB74D,
            slots = listOf(
                AutoTemplateSlot(
                    1500, 0.85f, WorkspaceEffectPresets.FILTER_FADED, 0.85f,
                    animationComboId = ClipAnimationPresets.COMBO_ZOOM_FADE,
                    transitionToNextType = "cross_dissolve", transitionDurationMs = 600
                ),
                AutoTemplateSlot(
                    1500, 0.85f, WorkspaceEffectPresets.FILTER_SOFT_WARM, 0.85f,
                    animationComboId = ClipAnimationPresets.COMBO_ZOOM_FADE,
                    transitionToNextType = "cross_dissolve", transitionDurationMs = 600
                ),
                AutoTemplateSlot(
                    1500, 0.85f, WorkspaceEffectPresets.FILTER_ROSE, 0.85f,
                    animationComboId = ClipAnimationPresets.COMBO_ZOOM_FADE,
                    transitionToNextType = "cross_dissolve", transitionDurationMs = 600
                )
            )
        ),
        AutoTemplate(
            id = "auto_glitch_cut",
            name = "Glitch Cut",
            description = "Digital glitch cuts with shake.",
            accentArgb = 0xFF69F0AE,
            slots = listOf(
                AutoTemplateSlot(
                    600, 1.5f, WorkspaceEffectPresets.VFX_SCAN_GLITCH, 0.9f,
                    animationComboId = ClipAnimationPresets.COMBO_SHAKE_LOOP,
                    transitionToNextType = "glitch", transitionDurationMs = 250
                ),
                AutoTemplateSlot(
                    600, 1.0f, WorkspaceEffectPresets.VFX_CHROMATIC_SPLIT, 0.85f,
                    transitionToNextType = "glitch", transitionDurationMs = 250
                ),
                AutoTemplateSlot(
                    600, 1.5f, WorkspaceEffectPresets.PIXELATE, 0.7f,
                    animationComboId = ClipAnimationPresets.COMBO_SHAKE_LOOP,
                    transitionToNextType = "glitch", transitionDurationMs = 250
                ),
                AutoTemplateSlot(
                    600, 1.0f, WorkspaceEffectPresets.VFX_SCAN_GLITCH, 0.9f,
                    transitionToNextType = "glitch", transitionDurationMs = 250
                )
            )
        ),
        AutoTemplate(
            id = "auto_smooth_zoom",
            name = "Smooth Zoom",
            description = "Slow smooth zoom-ins.",
            accentArgb = 0xFF40C4FF,
            slots = listOf(
                AutoTemplateSlot(
                    2000, 0.75f, WorkspaceEffectPresets.FILTER_COOL, 0.8f,
                    animationInId = "ZOOM_IN", transitionToNextType = "zoom_push", transitionDurationMs = 500
                ),
                AutoTemplateSlot(
                    2000, 0.75f, WorkspaceEffectPresets.FILTER_TEAL_ORANGE, 0.8f,
                    animationInId = "ZOOM_IN", transitionToNextType = "zoom_push", transitionDurationMs = 500
                )
            )
        ),
        AutoTemplate(
            id = "auto_split_blur",
            name = "Split Blur",
            description = "Split-screen tiles mixed with blur.",
            accentArgb = 0xFFE040FB,
            slots = listOf(
                AutoTemplateSlot(
                    1000, 1.0f, WorkspaceEffectPresets.SPLIT_2, 0.9f,
                    transitionToNextType = "blur", transitionDurationMs = 400
                ),
                AutoTemplateSlot(
                    1000, 0.6f, WorkspaceEffectPresets.BACKGROUND_BLUR, 0.8f,
                    animationInId = "BLUR_IN", transitionToNextType = "blur", transitionDurationMs = 400
                ),
                AutoTemplateSlot(
                    1000, 1.0f, WorkspaceEffectPresets.SPLIT_3, 0.9f,
                    transitionToNextType = "blur", transitionDurationMs = 400
                ),
                AutoTemplateSlot(
                    1000, 0.6f, WorkspaceEffectPresets.SOFT_BOKEH, 0.8f,
                    animationInId = "BLUR_IN", transitionToNextType = "blur", transitionDurationMs = 400
                )
            )
        ),
        AutoTemplate(
            id = "auto_cinematic",
            name = "Cinematic",
            description = "Film colour with vignette and fade to black.",
            accentArgb = 0xFFFFD740,
            slots = listOf(
                AutoTemplateSlot(
                    1800, 0.8f, WorkspaceEffectPresets.CINEMATIC_FILM, 0.9f,
                    animationComboId = ClipAnimationPresets.COMBO_ZOOM_FADE,
                    transitionToNextType = "fade_black", transitionDurationMs = 600
                ),
                AutoTemplateSlot(
                    1800, 0.8f, WorkspaceEffectPresets.VFX_VIGNETTE, 0.85f,
                    animationComboId = ClipAnimationPresets.COMBO_ZOOM_FADE,
                    transitionToNextType = "fade_black", transitionDurationMs = 600
                ),
                AutoTemplateSlot(
                    1800, 0.8f, WorkspaceEffectPresets.RETRO_35MM, 0.85f,
                    animationComboId = ClipAnimationPresets.COMBO_ZOOM_FADE,
                    transitionToNextType = "fade_black", transitionDurationMs = 600
                )
            )
        )
    )

    fun byId(id: String): AutoTemplate? = templates.firstOrNull { it.id == id }
}

object AutoTemplatePlanner {
    private const val MAX_ITERATIONS = 10_000
    private const val MIN_TOTAL_SOURCE_MS = 200L
    private const val MIN_REMAINING_OUTPUT_MS = 250.0

    fun plan(template: AutoTemplate, sources: List<AutoTemplateSource>): AutoTemplatePlan? {
        val validSources = sources.filter { it.spanMs > 0 }
        if (validSources.isEmpty()) return null

        val totalSourceMs = validSources.sumOf { it.spanMs }
        if (totalSourceMs < MIN_TOTAL_SOURCE_MS) return null

        val slots = template.slots
        val slotCount = slots.size

        val cycleSourceMs = slots.sumOf { it.outputDurationMs.toDouble() * it.speed.toDouble() }
        if (cycleSourceMs <= 0.0) return null

        val estimatedClips = ceil(totalSourceMs / cycleSourceMs) * slotCount
        val slotScale = if (estimatedClips <= 72) 1 else ceil(estimatedClips / 72.0).toInt().coerceAtLeast(1)

        val clips = mutableListOf<PlannedAutoClip>()
        var cursorSourceIdx = 0
        var cursorPos = validSources[0].trimStartMs
        var slotCounter = 0
        var iterations = 0

        while (true) {
            iterations++
            if (iterations > MAX_ITERATIONS) break

            // Move cursor to a source that still has remaining frames.
            while (cursorSourceIdx < validSources.size) {
                val src = validSources[cursorSourceIdx]
                if (cursorPos < src.trimEndMs) break
                cursorSourceIdx++
                if (cursorSourceIdx < validSources.size) {
                    cursorPos = validSources[cursorSourceIdx].trimStartMs
                }
            }
            if (cursorSourceIdx >= validSources.size) break

            // Total source remaining from the cursor position to the end of all sources.
            var totalRemaining = 0L
            for (i in cursorSourceIdx until validSources.size) {
                val src = validSources[i]
                val start = if (i == cursorSourceIdx) cursorPos else src.trimStartMs
                totalRemaining += (src.trimEndMs - start).coerceAtLeast(0)
            }
            if (totalRemaining <= 0) break

            val slot = slots[slotCounter % slotCount]
            val effectiveOutputMs = slot.outputDurationMs * slotScale
            var needSourceMs = (effectiveOutputMs.toDouble() * slot.speed.toDouble()).roundToLong().coerceAtLeast(1)

            if (totalRemaining < needSourceMs) {
                // Final partial slot: consume everything left with this slot's styling.
                val remainingOutput = totalRemaining / slot.speed.toDouble()
                val canMergeWithLast = remainingOutput < MIN_REMAINING_OUTPUT_MS &&
                    clips.isNotEmpty() &&
                    clips.last().sourceClipId == validSources[cursorSourceIdx].clipId &&
                    clips.last().trimEndMs == cursorPos

                if (canMergeWithLast) {
                    val last = clips.last()
                    val currentEnd = validSources[cursorSourceIdx].trimEndMs
                    clips.removeAt(clips.lastIndex)
                    clips.add(
                        last.copy(
                            trimEndMs = currentEnd,
                            transitionToNextType = null
                        )
                    )
                    // Finish as specified by the exception rule.
                    break
                } else {
                    var tempIdx = cursorSourceIdx
                    var tempPos = cursorPos
                    while (tempIdx < validSources.size) {
                        val src = validSources[tempIdx]
                        val start = maxOf(tempPos, src.trimStartMs)
                        val end = src.trimEndMs
                        if (end > start) {
                            clips.add(
                                PlannedAutoClip(
                                    sourceClipId = src.clipId,
                                    trimStartMs = start,
                                    trimEndMs = end,
                                    speed = slot.speed,
                                    effectId = slot.effectId,
                                    effectIntensity = slot.effectIntensity,
                                    animationComboId = slot.animationComboId,
                                    animationInId = slot.animationInId,
                                    transitionToNextType = null,
                                    transitionDurationMs = slot.transitionDurationMs,
                                    slotIndex = slotCounter % slotCount
                                )
                            )
                        }
                        tempIdx++
                        if (tempIdx < validSources.size) {
                            tempPos = validSources[tempIdx].trimStartMs
                        }
                    }
                    break
                }
            } else {
                // Consume needSourceMs, splitting across source boundaries if necessary.
                var remainingNeed = needSourceMs
                var segStart = cursorPos
                var segIdx = cursorSourceIdx

                while (remainingNeed > 0) {
                    if (segIdx >= validSources.size) break
                    val src = validSources[segIdx]
                    val start = maxOf(segStart, src.trimStartMs)
                    val available = src.trimEndMs - start
                    if (available <= 0) {
                        segIdx++
                        segStart = if (segIdx < validSources.size) validSources[segIdx].trimStartMs else segStart
                        continue
                    }

                    val consume = minOf(available, remainingNeed)
                    val segEnd = start + consume

                    // Only the last segment of a slot may carry a transition, and only if more source remains.
                    var transType: String? = null
                    var transDur = slot.transitionDurationMs
                    val isLastSegment = consume == remainingNeed
                    if (isLastSegment) {
                        var moreRemains = false
                        var checkIdx = segIdx
                        var checkPos = segEnd
                        while (checkIdx < validSources.size) {
                            val cs = validSources[checkIdx]
                            val csStart = maxOf(checkPos, cs.trimStartMs)
                            if (cs.trimEndMs > csStart) {
                                moreRemains = true
                                break
                            }
                            checkIdx++
                            checkPos = if (checkIdx < validSources.size) validSources[checkIdx].trimStartMs else checkPos
                        }
                        if (moreRemains) {
                            transType = slot.transitionToNextType
                            transDur = slot.transitionDurationMs
                        }
                    }

                    clips.add(
                        PlannedAutoClip(
                            sourceClipId = src.clipId,
                            trimStartMs = start,
                            trimEndMs = segEnd,
                            speed = slot.speed,
                            effectId = slot.effectId,
                            effectIntensity = slot.effectIntensity,
                            animationComboId = slot.animationComboId,
                            animationInId = slot.animationInId,
                            transitionToNextType = transType,
                            transitionDurationMs = transDur,
                            slotIndex = slotCounter % slotCount
                        )
                    )

                    remainingNeed -= consume
                    segStart = segEnd
                    if (segEnd >= src.trimEndMs) {
                        segIdx++
                        segStart = if (segIdx < validSources.size) validSources[segIdx].trimStartMs else segEnd
                    }
                }

                cursorSourceIdx = segIdx
                cursorPos = segStart
                slotCounter++
            }
        }

        if (clips.isEmpty()) return null
        val totalOutputMs = clips.sumOf { it.outputDurationMs }
        return AutoTemplatePlan(template.id, clips, totalOutputMs, slotScale)
    }
}
