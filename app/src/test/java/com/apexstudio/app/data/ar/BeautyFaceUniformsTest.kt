package com.apexstudio.app.data.ar

import android.graphics.PointF
import android.graphics.Rect
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BeautyFaceUniformsTest {

    private fun face(
        bounds: Rect = Rect(100, 100, 500, 600),
        leftEye: PointF? = PointF(250f, 300f),
        rightEye: PointF? = PointF(400f, 300f),
        imageWidth: Int = 1000,
        imageHeight: Int = 1000
    ) = DetectedFaceData(
        bounds = bounds,
        leftEye = leftEye,
        rightEye = rightEye,
        noseBase = null,
        mouthCenter = null,
        leftCheek = null,
        rightCheek = null,
        headEulerAngleY = 0f,
        headEulerAngleZ = 0f,
        imageWidth = imageWidth,
        imageHeight = imageHeight
    )

    @Test
    fun bounds_areYFlippedIntoGlUvSpace() {
        val uniforms = face().toBeautyUniforms()
        assertTrue(uniforms.present)
        // Image space: left=0.1, top=0.1, right=0.5, bottom=0.6.
        // GL UV: (left, 1-bottom, right, 1-top) = (0.1, 0.4, 0.5, 0.9).
        assertArrayEquals(
            floatArrayOf(0.1f, 0.4f, 0.5f, 0.9f),
            uniforms.bounds,
            0.0001f
        )
    }

    @Test
    fun eyes_useLandmarksWithYFlip() {
        val uniforms = face().toBeautyUniforms()
        assertArrayEquals(floatArrayOf(0.25f, 0.7f), uniforms.leftEye, 0.0001f)
        assertArrayEquals(floatArrayOf(0.40f, 0.7f), uniforms.rightEye, 0.0001f)
    }

    @Test
    fun eyes_fallBackToBoundsRelativeWhenLandmarksMissing() {
        val uniforms = face(leftEye = null, rightEye = null).toBeautyUniforms()
        // Bounds-relative: x = 0.1 + 0.38*0.4 = 0.252; y = 1 - (0.1 + 0.40*0.5) = 0.7.
        assertArrayEquals(floatArrayOf(0.252f, 0.7f), uniforms.leftEye, 0.0001f)
        // x = 0.1 + 0.62*0.4 = 0.348.
        assertArrayEquals(floatArrayOf(0.348f, 0.7f), uniforms.rightEye, 0.0001f)
    }

    @Test
    fun emptyList_mapsToNull() {
        assertNull(emptyList<DetectedFaceData>().toBeautyUniformsOrNull())
    }

    @Test
    fun largestFaceWins() {
        val small = face(bounds = Rect(0, 0, 100, 100))
        val large = face(bounds = Rect(100, 100, 500, 600))
        val uniforms = listOf(small, large).toBeautyUniformsOrNull()
        assertEquals(0.5f, uniforms!!.bounds[2]) // right edge of the large face
    }

    @Test
    fun zeroImageSize_isAbsent() {
        val uniforms = face(imageWidth = 0, imageHeight = 0).toBeautyUniforms()
        assertFalse(uniforms.present)
    }
}
