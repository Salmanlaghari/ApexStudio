package com.apexstudio.app.data.filter

import com.apexstudio.app.domain.model.BeautySettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Beauty effect construction + shader contract.
 *
 * The factory is the single construction point shared by the preview and
 * both export paths; these tests pin the "no node when default or faceless"
 * rule that keeps beauty zero-cost for projects that don't use it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BeautyGlEffectTest {

    private val face = BeautyFaceUniforms(
        present = true,
        bounds = floatArrayOf(0.1f, 0.4f, 0.5f, 0.9f),
        leftEye = floatArrayOf(0.25f, 0.7f),
        rightEye = floatArrayOf(0.4f, 0.7f)
    )

    @Test
    fun factory_defaultSettings_returnsNull() {
        assertNull(BeautyGlEffectFactory.create(BeautySettings(), face))
    }

    @Test
    fun factory_noFace_usesFallbackGeometry() {
        // Sliders must visibly apply even before/without face detection;
        // dropping the node made beauty look broken on device.
        val settings = BeautySettings(skinSmooth = 0.5f)
        assertTrue(BeautyGlEffectFactory.create(settings, null) is BeautyGlEffect)
        assertTrue(
            BeautyGlEffectFactory.create(settings, BeautyFaceUniforms.ABSENT) is BeautyGlEffect
        )
    }

    @Test
    fun factory_nonDefaultWithFace_createsEffect() {
        val effect = BeautyGlEffectFactory.create(BeautySettings(whiten = 0.4f), face)
        assertTrue(effect is BeautyGlEffect)
    }

    @Test
    fun shader_declaresBeautyUniformsAndPassthroughGuard() {
        val shader = BeautyGlEffect.FRAGMENT_SHADER
        assertTrue(shader.contains("uniform float uSkinSmooth"))
        assertTrue(shader.contains("uniform float uWhiten"))
        assertTrue(shader.contains("uniform float uEyeSharpen"))
        assertTrue(shader.contains("uniform float uFacePresent"))
        assertTrue(shader.contains("uniform vec4 uFaceBounds"))
        assertTrue(shader.contains("uFacePresent < 0.5"))
    }

    @Test
    fun shader_neverUsesInvertedSmoothstep() {
        // smoothstep(edge0 > edge1) is undefined behaviour in GLSL ES; the
        // masks must be written as 1.0 - smoothstep(lo, hi, x).
        val shader = BeautyGlEffect.FRAGMENT_SHADER
        assertFalse(shader.contains("smoothstep(1.05, 0.8"))
        assertFalse(shader.contains("smoothstep(1.0, 0.4"))
        assertTrue(shader.contains("1.0 - smoothstep(0.8, 1.05, faceDist)"))
        assertTrue(shader.contains("1.0 - smoothstep(0.4, 1.0, dl)"))
    }
}
