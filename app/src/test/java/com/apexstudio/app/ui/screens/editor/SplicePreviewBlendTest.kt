package com.apexstudio.app.ui.screens.editor

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Splice preview alphas must match export blend semantics
 * (PipOverlayGlEffect): strength 1 = pure blend (black background
 * disappears under Screen), strength 0 = plain overlay.
 */
class SplicePreviewBlendTest {

    private val delta = 1e-6f

    @Test
    fun strengthOne_usesOnlyBlend() {
        val (srcOver, blend) = splicePreviewAlphas(1f, 0.8f)
        assertEquals(0f, srcOver, delta)
        assertEquals(0.8f, blend, delta)
    }

    @Test
    fun strengthZero_usesOnlySrcOver() {
        val (srcOver, blend) = splicePreviewAlphas(0f, 0.8f)
        assertEquals(0.8f, srcOver, delta)
        assertEquals(0f, blend, delta)
    }

    @Test
    fun strengthHalf_splitsEvenly() {
        val (srcOver, blend) = splicePreviewAlphas(0.5f, 0.8f)
        assertEquals(0.4f, srcOver, delta)
        assertEquals(0.4f, blend, delta)
    }

    @Test
    fun opacityScalesBoth() {
        val (srcOver, blend) = splicePreviewAlphas(0.25f, 0.5f)
        assertEquals(0.375f, srcOver, delta)
        assertEquals(0.125f, blend, delta)
    }

    @Test
    fun outOfRange_clamped() {
        val (srcOver1, blend1) = splicePreviewAlphas(2f, 1.5f)
        assertEquals(0f, srcOver1, delta)
        assertEquals(1f, blend1, delta)
        val (srcOver2, blend2) = splicePreviewAlphas(-1f, -0.5f)
        assertEquals(0f, srcOver2, delta)
        assertEquals(0f, blend2, delta)
    }
}
