package com.apexstudio.app.data.segmentation

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Flatten-over-backdrop blend for the alpha-less export path. */
class MatteCompositorTest {

    private fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun `fully opaque foreground is preserved`() {
        val px = intArrayOf(argb(255, 200, 100, 50))
        val out = MatteCompositor.compositeOverSolid(px, MatteCompositor.DEFAULT_BACKDROP_ARGB)
        assertArrayEquals(intArrayOf(argb(255, 200, 100, 50)), out)
    }

    @Test
    fun `fully transparent foreground yields the backdrop`() {
        val px = intArrayOf(argb(0, 200, 100, 50))
        val black = MatteCompositor.compositeOverSolid(px, MatteCompositor.DEFAULT_BACKDROP_ARGB)
        assertArrayEquals(intArrayOf(argb(255, 0, 0, 0)), black)
        val white = MatteCompositor.compositeOverSolid(px, argb(255, 255, 255, 255))
        assertArrayEquals(intArrayOf(argb(255, 255, 255, 255)), white)
    }

    @Test
    fun `half alpha blends halfway`() {
        val px = intArrayOf(argb(128, 255, 0, 0))
        val out = MatteCompositor.compositeOverSolid(px, MatteCompositor.DEFAULT_BACKDROP_ARGB)
        // 255 * 128 / 255 = 128
        assertEquals(argb(255, 128, 0, 0), out[0])
    }

    @Test
    fun `output alpha is always opaque`() {
        val px = intArrayOf(argb(0, 1, 2, 3), argb(77, 9, 9, 9), argb(255, 5, 5, 5))
        val out = MatteCompositor.compositeOverSolid(px, MatteCompositor.DEFAULT_BACKDROP_ARGB)
        out.forEach { assertEquals(0xFF, (it ushr 24) and 0xFF) }
    }
}
