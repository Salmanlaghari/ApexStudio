package com.apexstudio.app.data.gl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Verifies the CPU preview composite against the builtin branch of
 * [PackedTransitionGlEffect]'s fragment shader. Expected values are derived
 * from the GLSL, branch by branch — including the wipe branches, whose
 * reveal direction in the shader is the opposite of the picker's old
 * illustrative canvas (the preview intentionally mirrors the shader, i.e.
 * the export, not the old canvas).
 */
class TransitionCompositeMathTest {

    private val red = 0xFFFF0000.toInt()
    private val green = 0xFF00FF00.toInt()
    private val blue = 0xFF0000FF.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    private fun solid(color: Int, w: Int, h: Int) = IntArray(w * h) { color }

    private fun assertChannelNear(expected: Int, actual: Int, channelShift: Int) {
        val e = (expected shr channelShift) and 0xFF
        val a = (actual shr channelShift) and 0xFF
        assertTrue("channel $channelShift: expected ~$e but was $a", abs(e - a) <= 2)
    }

    @Test
    fun builtinTypeIndexCoversEveryBuiltinId() {
        assertEquals(0, PackedTransitionGlEffect.builtinTypeIndex("cross_dissolve"))
        assertEquals(1, PackedTransitionGlEffect.builtinTypeIndex("wipe_left"))
        assertEquals(5, PackedTransitionGlEffect.builtinTypeIndex("fade_black"))
        assertEquals(6, PackedTransitionGlEffect.builtinTypeIndex("dip_white"))
        assertEquals(12, PackedTransitionGlEffect.builtinTypeIndex("slide_up"))
        assertEquals(17, PackedTransitionGlEffect.builtinTypeIndex("crosswarp"))
        assertNull(PackedTransitionGlEffect.builtinTypeIndex("glpro_BlockDissolve"))
        assertNull(PackedTransitionGlEffect.builtinTypeIndex("does_not_exist"))
    }

    @Test
    fun dissolveEndpointsAndMidpoint() {
        val w = 8
        val h = 4
        val a = solid(red, w, h)
        val b = solid(blue, w, h)
        val atStart = TransitionCompositeMath.composite(a, b, w, h, 0, 0f, 2f)
        val atEnd = TransitionCompositeMath.composite(a, b, w, h, 0, 1f, 2f)
        val atMid = TransitionCompositeMath.composite(a, b, w, h, 0, 0.5f, 2f)
        assertTrue(atStart.all { it == red })
        assertTrue(atEnd.all { it == blue })
        assertChannelNear(0xFF7F007F.toInt(), atMid[0], 16)
        assertChannelNear(0xFF7F007F.toInt(), atMid[0], 0)
    }

    /**
     * Regression guard for the black-screen device bug: with bright opaque
     * A/B inputs, EVERY builtin branch (typeIndex 0..17) at 0, 0.5 and 1 must
     * produce fully opaque pixels (alpha 0xFF — packed alpha 0 must never
     * leak through) and must not collapse to an all-black frame. The single
     * intentional exception is fade/dip-to-black (type 5) at its exact
     * midpoint, whose defined output IS opaque black; alpha is still 0xFF
     * there, and that case is asserted as such rather than exempted silently.
     */
    @Test
    fun everyBuiltinTypeIsOpaqueAndNeverAllBlackWithBrightInputs() {
        val w = 16
        val h = 16
        val a = solid(red, w, h)
        val b = solid(blue, w, h)
        for (typeIndex in 0..17) {
            for (progress in listOf(0f, 0.5f, 1f)) {
                val out = TransitionCompositeMath.composite(a, b, w, h, typeIndex, progress, 1f)
                assertEquals(w * h, out.size)
                assertTrue(
                    "type=$typeIndex progress=$progress: expected every alpha == 0xFF",
                    out.all { ((it ushr 24) and 0xFF) == 0xFF },
                )
                val intentionalDipBlack = typeIndex == 5 && progress == 0.5f
                if (intentionalDipBlack) {
                    assertTrue(
                        "type=5 progress=0.5: expected the defined opaque-black midpoint",
                        out.all { it == black },
                    )
                } else {
                    assertTrue(
                        "type=$typeIndex progress=$progress: output must not be all black",
                        out.any { it != black },
                    )
                }
            }
        }
        // Dissolve midpoint is a true 50/50 mix of bright red and bright blue.
        val mid = TransitionCompositeMath.composite(a, b, w, h, 0, 0.5f, 1f)
        assertTrue(mid.all { ((it ushr 24) and 0xFF) == 0xFF })
        assertChannelNear(0xFF7F007F.toInt(), mid[0], 16)
        assertChannelNear(0xFF7F007F.toInt(), mid[0], 0)
        assertChannelNear(0xFF7F007F.toInt(), mid[mid.lastIndex], 16)
        assertChannelNear(0xFF7F007F.toInt(), mid[mid.lastIndex], 0)
    }

    @Test
    fun fadeToBlackIsBlackAtMidpoint() {
        val w = 8
        val h = 4
        val a = solid(white, w, h)
        val b = solid(red, w, h)
        val mid = TransitionCompositeMath.composite(a, b, w, h, 5, 0.5f, 2f)
        val start = TransitionCompositeMath.composite(a, b, w, h, 5, 0f, 2f)
        val end = TransitionCompositeMath.composite(a, b, w, h, 5, 1f, 2f)
        assertTrue(mid.all { it == black })
        assertTrue(start.all { it == white })
        assertTrue(end.all { it == red })
    }

    @Test
    fun fadeToWhiteIsWhiteAtMidpoint() {
        val w = 8
        val h = 4
        val mid = TransitionCompositeMath.composite(
            solid(black, w, h), solid(red, w, h), w, h, 6, 0.5f, 2f,
        )
        assertTrue(mid.all { it == white })
    }

    @Test
    fun wipeLeftReplicatesShaderReveal() {
        // Shader branch 1: reveal = smoothstep(p * 1.12 - 0.06 ± 0.04, 1 - u),
        // output = mix(A, B, reveal). At p = 0.5 the left of the frame is B
        // and the right is A; the feather sits at u = 0.5.
        val w = 100
        val h = 4
        val out = TransitionCompositeMath.composite(
            solid(red, w, h), solid(blue, w, h), w, h, 1, 0.5f, 25f,
        )
        assertEquals(blue, out[10])
        assertEquals(red, out[90])
    }

    @Test
    fun slideLeftShiftsOutgoingFrame() {
        // Shader branch 3 at p = 0.5: left half shows A sampled at u + 0.5,
        // right half shows B. A encodes its column as a grey ramp.
        val w = 100
        val h = 4
        val ramp = IntArray(w * h) { idx ->
            val x = idx % w
            val g = (x * 255) / (w - 1)
            (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        }
        val out = TransitionCompositeMath.composite(
            ramp, solid(blue, w, h), w, h, 3, 0.5f, 25f,
        )
        // Output column 10 samples A at u = 0.605 -> grey ~154.
        val grey = (out[10] shr 16) and 0xFF
        assertTrue("expected shifted A grey ~154 but was $grey", abs(grey - 154) <= 3)
        assertEquals(blue, out[60])
    }

    @Test
    fun clockWipeRevealsByAngle() {
        // Shader branch 10: pixels whose polar angle fraction <= p show B.
        // Angle 0 points along +u and grows counter-clockwise (GL y-up).
        val w = 100
        val h = 100
        val out = TransitionCompositeMath.composite(
            solid(red, w, h), solid(blue, w, h), w, h, 10, 0.25f, 1f,
        )
        // u ~ 0.78, v ~ 0.78 (row 21): angle fraction ~0.125 -> B.
        assertEquals(blue, out[21 * w + 78])
        // u ~ 0.5, v ~ 0.1 (row 90): angle fraction ~0.75 -> A.
        assertEquals(red, out[90 * w + 50])
    }

    @Test
    fun pixelizeAtStartShowsOutgoing() {
        val w = 16
        val h = 16
        val out = TransitionCompositeMath.composite(
            solid(green, w, h), solid(blue, w, h), w, h, 16, 0f, 1f,
        )
        assertTrue(out.all { it == green })
    }

    @Test
    fun boxBlurAveragesNeighbours() {
        val w = 5
        val h = 1
        val pixels = intArrayOf(black, black, white, black, black)
        val blurred = TransitionCompositeMath.boxBlur(pixels, w, h, 1)
        // Centre pixel averages black, white, black -> ~85 per channel.
        val centre = (blurred[2] shr 16) and 0xFF
        assertTrue("expected blurred centre ~85 but was $centre", abs(centre - 85) <= 2)
    }
}
