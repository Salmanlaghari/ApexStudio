package com.apexstudio.app.data.layer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class NovaLayerArtTest {

    private fun assertFloatEquals(expected: Float, actual: Float, delta: Float = 0.001f) {
        assertTrue(
            "Expected $expected but was $actual",
            abs(expected - actual) <= delta
        )
    }

    @Test
    fun polygonPoints_pointCounts() {
        assertEquals(3, NovaLayerMath.polygonPoints(3, 0f, 0f, 50f).size)
        assertEquals(5, NovaLayerMath.polygonPoints(5, 0f, 0f, 50f).size)
        assertEquals(6, NovaLayerMath.polygonPoints(6, 0f, 0f, 50f).size)
        assertEquals(4, NovaLayerMath.polygonPoints(4, 0f, 0f, 50f).size)
        assertEquals(0, NovaLayerMath.polygonPoints(0, 0f, 0f, 50f).size)
    }

    @Test
    fun polygonPoints_firstVertexAtTop() {
        val points = NovaLayerMath.polygonPoints(5, 100f, 100f, 50f)
        assertEquals(5, points.size)
        assertFloatEquals(100f, points[0].first)
        assertFloatEquals(50f, points[0].second)
    }

    @Test
    fun polygonPoints_customRotation() {
        val points = NovaLayerMath.polygonPoints(4, 0f, 0f, 10f, rotationDeg = 0f)
        assertFloatEquals(10f, points[0].first)
        assertFloatEquals(0f, points[0].second)
    }

    @Test
    fun diamondPoints_points() {
        val points = NovaLayerMath.diamondPoints(100f, 100f, 40f, 60f)
        assertEquals(4, points.size)
        assertEquals(100f to 40f, points[0])
        assertEquals(140f to 100f, points[1])
        assertEquals(100f to 160f, points[2])
        assertEquals(60f to 100f, points[3])
    }

    @Test
    fun trianglePoints_points() {
        val points = NovaLayerMath.trianglePoints(100f, 100f, 40f, 60f)
        assertEquals(3, points.size)
        assertEquals(100f to 40f, points[0])
        assertEquals(140f to 160f, points[1])
        assertEquals(60f to 160f, points[2])
    }

    @Test
    fun cameraKeyframes_zoomInMonotonicScale() {
        val keyframes = NovaLayerMath.cameraKeyframes("zoom-in")
        assertEquals(2, keyframes.size)
        assertEquals(Triple(0L, 1f, 0f), keyframes[0])
        assertEquals(Triple(4000L, 1.35f, 0f), keyframes[1])
        assertTrue(keyframes[1].second > keyframes[0].second)
    }

    @Test
    fun cameraKeyframes_zoomOutMonotonicScale() {
        val keyframes = NovaLayerMath.cameraKeyframes("zoom-out")
        assertEquals(2, keyframes.size)
        assertTrue(keyframes[1].second < keyframes[0].second)
        assertFloatEquals(1.35f, keyframes[0].second)
        assertFloatEquals(1f, keyframes[1].second)
    }

    @Test
    fun cameraKeyframes_panLeftDirection() {
        val keyframes = NovaLayerMath.cameraKeyframes("pan-left")
        assertEquals(2, keyframes.size)
        assertFloatEquals(1.2f, keyframes[0].second)
        assertFloatEquals(1.2f, keyframes[1].second)
        assertFloatEquals(0.08f, keyframes[0].third)
        assertFloatEquals(-0.08f, keyframes[1].third)
        assertTrue(keyframes[1].third < keyframes[0].third)
    }

    @Test
    fun cameraKeyframes_panRightDirection() {
        val keyframes = NovaLayerMath.cameraKeyframes("pan-right")
        assertEquals(2, keyframes.size)
        assertFloatEquals(1.2f, keyframes[0].second)
        assertFloatEquals(1.2f, keyframes[1].second)
        assertFloatEquals(-0.08f, keyframes[0].third)
        assertFloatEquals(0.08f, keyframes[1].third)
        assertTrue(keyframes[1].third > keyframes[0].third)
    }

    @Test
    fun cameraKeyframes_unknownFallsBackToZoomIn() {
        assertEquals(
            NovaLayerMath.cameraKeyframes("zoom-in"),
            NovaLayerMath.cameraKeyframes("unknown-kind")
        )
        assertEquals(
            NovaLayerMath.cameraKeyframes("zoom-in"),
            NovaLayerMath.cameraKeyframes("")
        )
    }

    @Test
    fun shapeSides_values() {
        assertEquals(5, NovaLayerMath.shapeSides(NovaShape.PENTAGON))
        assertEquals(6, NovaLayerMath.shapeSides(NovaShape.HEXAGON))
        assertEquals(3, NovaLayerMath.shapeSides(NovaShape.TRIANGLE))
        assertEquals(4, NovaLayerMath.shapeSides(NovaShape.DIAMOND))
        assertEquals(0, NovaLayerMath.shapeSides(NovaShape.CIRCLE))
        assertEquals(0, NovaLayerMath.shapeSides(NovaShape.SQUARE))
        assertEquals(0, NovaLayerMath.shapeSides(NovaShape.ROUNDED))
        assertEquals(0, NovaLayerMath.shapeSides(NovaShape.RECTANGLE))
    }

    @Test
    fun labels_nonBlank() {
        NovaShape.values().forEach { shape ->
            assertTrue("NovaShape label blank for $shape", shape.label.isNotBlank())
        }
        NovaElement.values().forEach { element ->
            assertTrue("NovaElement label blank for $element", element.label.isNotBlank())
        }
        NovaTitleTemplate.values().forEach { template ->
            assertTrue(
                "NovaTitleTemplate label blank for $template",
                template.label.isNotBlank()
            )
            assertTrue(
                "NovaTitleTemplate description blank for $template",
                template.description.isNotBlank()
            )
        }
    }
}
