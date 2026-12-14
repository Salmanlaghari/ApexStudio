package com.apexstudio.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualCutoutMathTest {

    private fun stroke(
        erase: Boolean,
        points: List<ManualBrushPoint>,
        size: Float = 0.4f,
        opacity: Float = 1f,
        hardness: Float = 0.5f,
    ) = ManualBrushStroke(
        erase = erase,
        size = size,
        opacity = opacity,
        hardness = hardness,
        points = points,
    )

    private fun lineStroke(erase: Boolean = true, hardness: Float = 0.5f) = stroke(
        erase = erase,
        hardness = hardness,
        points = listOf(
            ManualBrushPoint(0.4f, 0.5f),
            ManualBrushPoint(0.6f, 0.5f),
        ),
    )

    @Test
    fun `no strokes alpha is 1`() {
        val settings = ManualCutoutSettings(originalUri = "file:///tmp/a.png")
        assertEquals(1f, ManualCutoutMath.alphaAt(settings, 0.5f, 0.5f, 1f), 0.0001f)
    }

    @Test
    fun `inverted with no strokes alpha is 0`() {
        val settings = ManualCutoutSettings(
            originalUri = "file:///tmp/a.png",
            inverted = true,
        )
        assertEquals(0f, ManualCutoutMath.alphaAt(settings, 0.5f, 0.5f, 1f), 0.0001f)
    }

    @Test
    fun `erase centre lowers alpha`() {
        val settings = ManualCutoutSettings(
            originalUri = "file:///tmp/a.png",
            strokes = listOf(lineStroke(erase = true)),
        )
        val centre = ManualCutoutMath.alphaAt(settings, 0.5f, 0.5f, 1f)
        assertTrue("centre alpha should be ~0 but was $centre", centre < 0.05f)

        val far = ManualCutoutMath.alphaAt(settings, 0.5f, 0.95f, 1f)
        assertEquals(1f, far, 0.0001f)
    }

    @Test
    fun `restore brings alpha back`() {
        val settings = ManualCutoutSettings(
            originalUri = "file:///tmp/a.png",
            strokes = listOf(
                lineStroke(erase = true),
                lineStroke(erase = false),
            ),
        )
        val centre = ManualCutoutMath.alphaAt(settings, 0.5f, 0.5f, 1f)
        assertEquals(1f, centre, 0.0001f)
    }

    @Test
    fun `hardness falloff gives partial alpha midway`() {
        // size 0.4 -> radius 0.2, hardness 0.5 -> inner 0.1, outer 0.2.
        // Point at distance 0.15 from line is midway: smoothstep(0.5)=0.5 strength.
        val settings = ManualCutoutSettings(
            originalUri = "file:///tmp/a.png",
            strokes = listOf(lineStroke(erase = true, hardness = 0.5f)),
        )
        val mid = ManualCutoutMath.alphaAt(settings, 0.5f, 0.65f, 1f)
        assertTrue("mid alpha expected ~0.5 but was $mid", mid in 0.35f..0.65f)

        // Fully inside inner radius
        val inner = ManualCutoutMath.alphaAt(settings, 0.5f, 0.55f, 1f)
        assertTrue("inner alpha should be ~0 but was $inner", inner < 0.05f)

        // Fully outside outer radius
        val outer = ManualCutoutMath.alphaAt(settings, 0.5f, 0.75f, 1f)
        assertEquals(1f, outer, 0.0001f)
    }

    @Test
    fun `NaN values are sanitized`() {
        val dirty = ManualCutoutSettings(
            originalUri = "file:///tmp/a.png",
            strokes = listOf(
                ManualBrushStroke(
                    erase = true,
                    size = Float.NaN,
                    opacity = Float.NaN,
                    hardness = Float.POSITIVE_INFINITY,
                    points = listOf(
                        ManualBrushPoint(Float.NaN, Float.POSITIVE_INFINITY),
                        ManualBrushPoint(-5f, 2f),
                        ManualBrushPoint(0.5f, 0.5f),
                    ),
                )
            ),
        )
        val clean = ManualCutoutMath.sanitized(dirty)
        assertTrue(clean.strokes.isNotEmpty())
        val s = clean.strokes[0]
        assertTrue(s.size.isFinite())
        assertTrue(s.opacity.isFinite() && s.opacity in 0f..1f)
        assertTrue(s.hardness.isFinite() && s.hardness in 0f..1f)
        s.points.forEach { p ->
            assertTrue(p.x.isFinite() && p.x in 0f..1f)
            assertTrue(p.y.isFinite() && p.y in 0f..1f)
        }
        val alpha = ManualCutoutMath.alphaAt(clean, Float.NaN, Float.NaN, Float.NaN)
        assertTrue(alpha.isFinite() && alpha in 0f..1f)

        // Also alphaAt on unsanitized settings must stay finite / in range.
        val rawAlpha = ManualCutoutMath.alphaAt(dirty, 0.5f, 0.5f, 1f)
        assertTrue(rawAlpha.isFinite() && rawAlpha in 0f..1f)
    }

    @Test
    fun `opacity scales erase effect`() {
        val half = ManualCutoutSettings(
            originalUri = "file:///tmp/a.png",
            strokes = listOf(
                stroke(
                    erase = true,
                    opacity = 0.5f,
                    points = listOf(
                        ManualBrushPoint(0.4f, 0.5f),
                        ManualBrushPoint(0.6f, 0.5f),
                    ),
                )
            ),
        )
        val centre = ManualCutoutMath.alphaAt(half, 0.5f, 0.5f, 1f)
        assertEquals(0.5f, centre, 0.001f)
    }

    @Test
    fun `sanitized caps strokes and points`() {
        val manyPoints = List(3000) { ManualBrushPoint(0.5f, 0.5f) }
        val manyStrokes = List(600) {
            ManualBrushStroke(
                erase = true,
                size = 0.1f,
                opacity = 1f,
                hardness = 0.5f,
                points = manyPoints,
            )
        }
        val clean = ManualCutoutMath.sanitized(
            ManualCutoutSettings(originalUri = "x", strokes = manyStrokes)
        )
        assertTrue(clean.strokes.size <= 500)
        assertTrue(clean.strokes.all { it.points.size <= 2000 })
    }
}
