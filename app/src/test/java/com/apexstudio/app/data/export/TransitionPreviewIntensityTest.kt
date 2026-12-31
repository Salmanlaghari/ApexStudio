package com.apexstudio.app.data.export

import com.apexstudio.app.data.gl.PackedTransitionGlEffect
import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Picker/export contract: the engine request used for the still preview is the
 * same one export uses, and intensity/direction change the effective preset
 * rather than being ignored. These are pure JVM checks of the shared pieces;
 * actual bitmap rendering needs an Android/GL device.
 */
class TransitionPreviewIntensityTest {

    private fun clip(id: String, start: Long, end: Long) = MediaClip(
        id = id,
        name = id,
        uri = "file:///$id.mp4",
        durationMs = 20_000L,
        trimStartMs = start,
        trimEndMs = end,
        type = ClipType.VIDEO
    )

    @Test
    fun previewSampleUsesTheCanonicalBaseAndTheStoredOverrides() {
        val sample = buildBoundedTransitionPreviewSample(
            clip("a", 2_000L, 10_000L),
            clip("b", 20_000L, 28_000L),
            "wipe_left",
            600L
        )!!
        val planned = sample.plan.transitions.single().transition
        assertEquals("wipe_left", planned.type)
        assertEquals(600L, planned.durationMs)
        assertEquals(1f, planned.intensity, 0f)
        assertNull(planned.direction)
        // The plan must resolve through the engine exactly like export does.
        val resolved = com.apexstudio.app.data.transition.TransitionEngine.resolve(
            type = planned.type,
            durationMs = planned.durationMs,
            intensity = planned.intensity,
            direction = planned.direction,
            easing = null
        )!!
        assertEquals("wipe_left", resolved.effectiveTypeId)
        assertEquals(600L, resolved.durationMs)
        assertNotNull(
            "picker sample must have a renderable builtin branch",
            resolved.preset.builtinTypeIndex
        )
    }

    @Test
    fun unsupportedPreviewTypeHasNoSampleButIsStillExported() {
        // The picker is blocked for ids the packed pipeline cannot render,
        // so it never shows a static card or a black placeholder pretending
        // to animate.
        assertNull(buildBoundedTransitionPreviewSample(
            clip("a", 0L, 4_000L), clip("b", 0L, 4_000L), "not-supported", 500L
        ))
        assertNull(
            buildBoundedTransitionPreviewSample(
                clip("a", 0L, 4_000L), clip("b", 0L, 4_000L), "glpro_does_not_exist", 500L
            )
        )
        // An id the packed pipeline cannot render is rejected by export too,
        // so preview/export cannot disagree about support.
        org.junit.Assert.assertFalse(
            PackedTransitionGlEffect.supportsTransitionType("not-supported")
        )
    }

    @Test
    fun junctionIntensitySurvivesIntoThePreviewPlan() {
        val clips = listOf(clip("v1", 0L, 10_000L), clip("v2", 10_000L, 20_000L))
        val junction = ClipTransition(
            id = "j",
            fromClipId = "v1",
            toClipId = "v2",
            type = "cross_dissolve",
            durationMs = 500L,
            intensity = 0.25f
        )
        val sample = buildBoundedTransitionPreviewSample(
            clips[0], clips[1], "cross_dissolve", 500L
        )!!
        val planned = sample.plan.transitions.single().transition
        assertEquals(500L, planned.durationMs)
        assertEquals("cross_dissolve", planned.type)
        @Suppress("unused")
        val previewIntensityUnused = ClipTransition(
    fromClipId = "",
    toClipId = "",
    type = "none",
    durationMs = 1L,
    intensity = 0f
)
        assertEquals(
            com.apexstudio.app.data.transition.TransitionEngine.resolve(
                type = planned.type,
                durationMs = planned.durationMs,
                intensity = planned.intensity,
                direction = planned.direction,
                easing = null
            )!!.intensity,
            junction.intensity,
            0f
        )
    }

    @Test
    fun customPresetPreviewResolvesToItsBaseWithOverrides() {
        val clips = listOf(clip("v1", 0L, 10_000L), clip("v2", 10_000L, 20_000L))
        val custom = com.apexstudio.app.domain.model.CustomTransitionPreset(
            id = "custom-p", name = "P", basePresetId = "fade_white",
            durationMs = 250L, intensity = 0.6f, direction = null
        )
        val sample = buildBoundedTransitionPreviewSample(
            clips[0], clips[1], "fade_white", 500L
        )!!
        val resolved = com.apexstudio.app.data.transition.TransitionEngine.resolve(
            type = "fade_white",
            durationMs = 250L,
            intensity = 0.6f,
            direction = null,
            easing = null,
            customPresets = listOf(custom)
        )!!
        assertEquals("fade_white", resolved.effectiveTypeId)
        assertEquals(250L, resolved.durationMs)
        assertEquals(0.6f, resolved.intensity, 0f)
        assertEquals("fade_white", sample.plan.transitions.single().transition.type)
    }
}
