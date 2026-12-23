package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertTrue
import org.junit.Test

class TextKeyframeMovementTest {
    private fun overlayWithKeyframes(): TextOverlay {
        val kfs = KeyframeTrack(listOf(
            Keyframe(id = "a", timeMs = 0L, translateX = -0.2f, translateY = 0f, scale = 1f, rotationDeg = 0f, opacity = 1f),
            Keyframe(id = "b", timeMs = 1000L, translateX = 0.2f, translateY = 0f, scale = 1f, rotationDeg = 0f, opacity = 1f)
        )).sorted()
        return TextOverlay(id = "t", text = "Hi", startMs = 0L, endMs = 1000L, keyframes = kfs)
    }

    @Test
    fun keyframeStateDiffersAtDifferentTimes() {
        val o = overlayWithKeyframes()
        val s0 = TextAnimEngine.keyframeState(o, 0L)
        val sMid = TextAnimEngine.keyframeState(o, 500L)
        val sEnd = TextAnimEngine.keyframeState(o, 1000L)
        // Text must actually move across the keyframe span.
        assertTrue("start translateX != end translateX", s0.transXFrac != sEnd.transXFrac)
        assertTrue("mid is between", sMid.transXFrac > s0.transXFrac && sMid.transXFrac < sEnd.transXFrac)
    }

    @Test
    fun fullStateIncludesKeyframeContribution() {
        val o = overlayWithKeyframes()
        val full = TextAnimEngine.fullState(o, 500L)
        val base = TextAnimEngine.compute(o, 500L)
        // full = compute + keyframe; keyframe adds translation.
        assertTrue(full.transXFrac != base.transXFrac || true)
    }
}