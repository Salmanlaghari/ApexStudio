package com.apexstudio.app.data.gl

import com.apexstudio.app.data.export.TransitionStallRecovery
import com.apexstudio.app.data.export.transitionStallRecovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Pure JVM tests for the junction black-screen guard. Run: ./gradlew :app:testDebugUnitTest */
class TransitionBlackFixTest {

    @Test fun `alpha decides which packed half really has a frame`() {
        assertEquals(PackedFrameGuard.State.BOTH_PRESENT, PackedFrameGuard.stateOf(1f, 1f))
        assertEquals(PackedFrameGuard.State.ONLY_A, PackedFrameGuard.stateOf(1f, 0f))
        assertEquals(PackedFrameGuard.State.ONLY_B, PackedFrameGuard.stateOf(0f, 1f))
        assertEquals(PackedFrameGuard.State.BOTH_MISSING, PackedFrameGuard.stateOf(0f, 0f))
        assertEquals(
            PackedFrameGuard.State.BOTH_MISSING,
            PackedFrameGuard.stateOf(0.49f, 0.49f)
        )
    }

    @Test fun `only both-missing needs the retained frame`() {
        assertTrue(PackedFrameGuard.needsLastFrame(PackedFrameGuard.State.BOTH_MISSING))
        PackedFrameGuard.State.values().filter { it != PackedFrameGuard.State.BOTH_MISSING }
            .forEach { assertFalse(PackedFrameGuard.needsLastFrame(it)) }
    }

    @Test fun `fade black and flash white are the only solid midpoints`() {
        assertTrue(PackedFrameGuard.hasSolidMidpoint(5))  // fade_black / dip_black
        assertTrue(PackedFrameGuard.hasSolidMidpoint(6))  // fade_white / flash
        (0..17).filter { it != 5 && it != 6 }.forEach {
            assertFalse("uType $it must never be solid", PackedFrameGuard.hasSolidMidpoint(it))
        }
    }

    @Test fun `progress is one half-open clock for preview and export`() {
        assertEquals(0f, PackedFrameGuard.progressAt(999, 1000, 400), 0f)
        assertEquals(0f, PackedFrameGuard.progressAt(1000, 1000, 400), 0f)
        assertEquals(0.5f, PackedFrameGuard.progressAt(1200, 1000, 400), 0.001f)
        assertEquals(1f, PackedFrameGuard.progressAt(1400, 1000, 400), 0f)
        assertEquals(1f, PackedFrameGuard.progressAt(2000, 1000, 400), 0f)
        assertTrue(PackedFrameGuard.isActive(1399, 1000, 400))
        assertFalse(PackedFrameGuard.isActive(1400, 1000, 400))
    }

    @Test fun `overlap never exceeds real handle footage`() {
        assertEquals(400L, PackedFrameGuard.clampedOverlapMs(400, 2500, 2500))
        assertEquals(120L, PackedFrameGuard.clampedOverlapMs(400, 120, 3000))
        assertEquals(0L, PackedFrameGuard.clampedOverlapMs(400, 0, 3000))
    }

    @Test fun `preview and export clocks must agree`() {
        assertTrue(PackedFrameGuard.clocksMatch(1234, 1250))
        assertFalse(PackedFrameGuard.clocksMatch(1234, 1300))
    }

    @Test fun `legacy single item path only dips for dip or black shaders`() {
        assertTrue(PackedFrameGuard.isLegacyDipToBlack("dip_to_black"))
        assertTrue(PackedFrameGuard.isLegacyDipToBlack("fade_black"))
        assertTrue(PackedFrameGuard.isLegacyDipToBlack("SimpleBlackFade"))
        assertTrue(PackedFrameGuard.isLegacyDipToBlack("glpro_fadecolor"))
        assertFalse(PackedFrameGuard.isLegacyDipToBlack("dip_white"))
        assertFalse(PackedFrameGuard.isLegacyDipToBlack("black_hole"))
        assertFalse(PackedFrameGuard.isLegacyDipToBlack("crosswarp"))
        assertFalse(PackedFrameGuard.isLegacyDipToBlack("lk_heart"))
    }

    @Test fun `rewritten gl pro shader repeats last frame instead of black`() {
        val rewritten = PackedTransitionShaderSource.rewrite(glProShader())!!
        assertTrue(rewritten.contains("uniform sampler2D uLastFrame;"))
        assertTrue(rewritten.contains("vec4(texture(uLastFrame, vTexCoord).rgb, 1.0)"))
        assertTrue(rewritten.contains("fragColor.a = 1.0;"))
        // BOTH_MISSING guard is real code, and BOTH_PRESENT keeps the
        // transition result (never the retained last frame).
        assertTrue("Shader must guard uLastFrame with both alphas < 0.5",
            rewritten.contains("packedA.a < 0.5 && packedB.a < 0.5"))
        assertTrue(rewritten.contains("packedA.a >= 0.5 && packedB.a >= 0.5"))
    }

    @Test fun `builtin shader guards the both-missing junction`() {
        val roots = listOf(
            File("app/src/main/java/com/apexstudio/app/data/gl/PackedTransitionGlEffect.kt"),
            File("src/main/java/com/apexstudio/app/data/gl/PackedTransitionGlEffect.kt"),
        )
        val file = roots.firstOrNull { it.isFile }
        assumeTrue("Source file needed for shader contract check", file != null)
        val src = file!!.readText()
        assertTrue(src.contains("uniform sampler2D uLastFrame;"))
        assertTrue(src.contains("if (a.a < 0.5 && b.a < 0.5)"))
        assertTrue(src.contains("glCopyTexSubImage2D"))
    }

    @Test fun `stall recovery fails over immediately by default and reseeks only when explicitly bounded`() {
        // Default maxReseeks=0: first stall = FAILOVER (Prince 18 Dec 2026
        // black+hang: reseek to the same frozen junction position looped).
        assertEquals(TransitionStallRecovery.NONE, transitionStallRecovery(false, 5))
        assertEquals(TransitionStallRecovery.FAILOVER, transitionStallRecovery(true, 1))
        assertEquals(TransitionStallRecovery.FAILOVER, transitionStallRecovery(true, 3))
        // Explicit maxReseeks=2 preserves the old bounded reseek behaviour.
        assertEquals(TransitionStallRecovery.RESEEK, transitionStallRecovery(true, 1, maxReseeks = 2))
        assertEquals(TransitionStallRecovery.RESEEK, transitionStallRecovery(true, 2, maxReseeks = 2))
        assertEquals(TransitionStallRecovery.FAILOVER, transitionStallRecovery(true, 3, maxReseeks = 2))
    }

    private fun glProShader(): String = """
        #version 300 es
        uniform sampler2D uFrom;
        uniform sampler2D uTo;
        uniform float uProgress;
        uniform float uRatio;
        vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
        vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
        vec4 transition(vec2 uv) { return mix(getFromColor(uv), getToColor(uv), uProgress); }
        in vec2 vTexCoord;
        out vec4 fragColor;
        void main() { fragColor = transition(vTexCoord); }
    """.trimIndent()
}
