package com.apexstudio.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextKeyframeEvaluatorTest {

    @Test
    fun clampsBeforeFirstAndAfterLastKeyframe() {
        val ov = TextOverlay(
            id = "t1",
            text = "Keyed",
            textKeyframes = listOf(
                TextKeyframe(id = "k1", timeMs = 1_000L, x = 0.2f, y = 0.3f, sizeScale = 1.0f, rotationDeg = 10f, opacity = 0.5f, fontFamily = "sans", isBold = false),
                TextKeyframe(id = "k2", timeMs = 3_000L, x = 0.8f, y = 0.7f, sizeScale = 2.0f, rotationDeg = 50f, opacity = 1.0f, fontFamily = "serif", isBold = true)
            )
        )
        val before = TextKeyframeEvaluator.evaluate(ov, 0L)
        assertEquals(0.2f, before.x, 0.0001f)
        assertEquals(0.5f, before.opacity, 0.0001f)
        assertEquals("sans", before.fontFamily)

        val after = TextKeyframeEvaluator.evaluate(ov, 5_000L)
        assertEquals(0.8f, after.x, 0.0001f)
        assertEquals(2.0f, after.sizeScale, 0.0001f)
        assertEquals("serif", after.fontFamily)
        assertTrue(after.isBold)
    }

    @Test
    fun interpolatesLinearlyAndHoldsDiscreteStyleUntilNextKeyframe() {
        val ov = TextOverlay(
            id = "t1",
            text = "Keyed",
            textKeyframes = listOf(
                TextKeyframe(id = "k1", timeMs = 0L, x = 0.0f, sizeScale = 1.0f, opacity = 0.0f, fontFamily = "sans", isBold = false),
                TextKeyframe(id = "k2", timeMs = 1_000L, x = 1.0f, sizeScale = 3.0f, opacity = 1.0f, fontFamily = "mono", isBold = true)
            )
        )
        val mid = TextKeyframeEvaluator.evaluate(ov, 500L)
        assertEquals(0.5f, mid.x, 0.001f)
        assertEquals(2.0f, mid.sizeScale, 0.001f)
        assertEquals(0.5f, mid.opacity, 0.001f)
        assertEquals("sans", mid.fontFamily)
        assertEquals(false, mid.isBold)
    }

    @Test
    fun addMoveDeleteAndAutoKeyframeOperateCleanly() {
        var ov = TextOverlay(id = "t1", text = "Auto", x = 0.4f, y = 0.4f, autoKeyframeEnabled = true)
        ov = TextKeyframeEvaluator.applyWithAutoKeyframe(ov, 500L) { it.copy(x = 0.7f, sizeScale = 1.5f) }
        assertEquals(1, ov.textKeyframes.size)
        val kfId = ov.textKeyframes.single().id
        assertEquals(0.7f, ov.textKeyframes.single().x, 0.0001f)

        ov = TextKeyframeEvaluator.move(ov, kfId, 1_200L)
        assertEquals(1_200L, ov.textKeyframes.single().timeMs)

        ov = TextKeyframeEvaluator.delete(ov, kfId)
        assertTrue(ov.textKeyframes.isEmpty())
    }
}
