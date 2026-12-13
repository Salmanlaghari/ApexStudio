package com.apexstudio.app.data.layer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class Model3dMathTest {

    private fun assertVecEquals(expected: Vec3, actual: Vec3, delta: Float = 0.001f) {
        assertEquals(expected.x, actual.x, delta)
        assertEquals(expected.y, actual.y, delta)
        assertEquals(expected.z, actual.z, delta)
    }

    private fun distance(a: Pair<Float, Float>, b: Pair<Float, Float>): Float {
        val dx = b.first - a.first
        val dy = b.second - a.second
        return sqrt(dx * dx + dy * dy)
    }

    // --- Vertex / face counts per kind ---

    @Test
    fun cube_vertexAndFaceCounts() {
        assertEquals(8, Model3dMath.vertices(Model3dKind.CUBE).size)
        assertEquals(6, Model3dMath.faces(Model3dKind.CUBE).size)
    }

    @Test
    fun pyramid_vertexAndFaceCounts() {
        assertEquals(5, Model3dMath.vertices(Model3dKind.PYRAMID).size)
        assertEquals(5, Model3dMath.faces(Model3dKind.PYRAMID).size)
    }

    @Test
    fun diamond_vertexAndFaceCounts() {
        assertEquals(6, Model3dMath.vertices(Model3dKind.DIAMOND).size)
        assertEquals(8, Model3dMath.faces(Model3dKind.DIAMOND).size)
    }

    @Test
    fun prism_vertexAndFaceCounts() {
        assertEquals(6, Model3dMath.vertices(Model3dKind.PRISM).size)
        assertEquals(5, Model3dMath.faces(Model3dKind.PRISM).size)
    }

    @Test
    fun allKinds_facesHaveValidIndicesAndShadeInRange() {
        for (kind in Model3dKind.entries) {
            val vertices = Model3dMath.vertices(kind)
            val faces = Model3dMath.faces(kind)
            assertTrue("$kind faces non-empty", faces.isNotEmpty())
            for (face in faces) {
                assertTrue("$kind face non-empty", face.indices.isNotEmpty())
                assertTrue(
                    "$kind shade ${face.shade} in 0.45..1",
                    face.shade in 0.45f..1f
                )
                for (index in face.indices) {
                    assertTrue(
                        "$kind index $index valid",
                        index in vertices.indices
                    )
                }
            }
        }
    }

    @Test
    fun cube_verticesAreUnitCorners() {
        val vertices = Model3dMath.vertices(Model3dKind.CUBE)
        for (v in vertices) {
            assertTrue(abs(v.x) == 1f)
            assertTrue(abs(v.y) == 1f)
            assertTrue(abs(v.z) == 1f)
        }
        assertEquals(8, vertices.distinct().size)
    }

    // --- Rotate ---

    @Test
    fun rotate_360_isIdentity() {
        val v = Vec3(0.5f, -1.2f, 2f)
        assertVecEquals(v, Model3dMath.rotate(v, 360f, 360f), 0.001f)
        assertVecEquals(v, Model3dMath.rotate(v, 360f, 0f), 0.001f)
        assertVecEquals(v, Model3dMath.rotate(v, 0f, 360f), 0.001f)
    }

    @Test
    fun rotate_0_isIdentity() {
        val v = Vec3(-0.3f, 0.7f, 1.1f)
        assertVecEquals(v, Model3dMath.rotate(v, 0f, 0f), 0.0001f)
    }

    @Test
    fun rotate_yaw90_mapsXtoZ() {
        val rotated = Model3dMath.rotate(Vec3(1f, 0f, 0f), 90f, 0f)
        assertEquals(0f, rotated.x, 0.001f)
        assertEquals(0f, rotated.y, 0.001f)
        assertEquals(-1f, rotated.z, 0.001f)
    }

    // --- Project ---

    @Test
    fun project_centre() {
        val (x, y) = Model3dMath.project(Vec3(0f, 0f, 0f), 100f, 200f, 50f)
        assertEquals(100f, x, 0.001f)
        assertEquals(200f, y, 0.001f)
    }

    @Test
    fun project_centreInvariantForAnyZ() {
        val (x, y) = Model3dMath.project(Vec3(0f, 0f, 1f), 10f, -20f, 30f)
        assertEquals(10f, x, 0.001f)
        assertEquals(-20f, y, 0.001f)
    }

    @Test
    fun project_perspectiveFormula() {
        // v.z = 0 => f = 1, so offset is x*scale, y*scale
        val (x, y) = Model3dMath.project(Vec3(1f, 2f, 0f), 0f, 0f, 10f)
        assertEquals(10f, x, 0.001f)
        assertEquals(20f, y, 0.001f)

        // v.z = 3.2 => f = 0.5, so offset is halved
        val (x2, y2) = Model3dMath.project(Vec3(1f, 2f, 3.2f), 0f, 0f, 10f)
        assertEquals(5f, x2, 0.001f)
        assertEquals(10f, y2, 0.001f)
    }

    // --- Face depth (supporting) ---

    @Test
    fun faceDepth_isAverageZ() {
        val rotated = listOf(
            Vec3(0f, 0f, 0f),
            Vec3(0f, 0f, 2f),
            Vec3(0f, 0f, 4f)
        )
        val face = Face(listOf(0, 1, 2), 1f)
        assertEquals(2f, Model3dMath.faceDepth(face, rotated), 0.001f)
    }

    // --- Bone chain ---

    @Test
    fun boneChain_count() {
        val chain = Model3dMath.boneChain(
            count = 4,
            baseX = 10f,
            baseY = 20f,
            length = 100f,
            angleDeg = 0f
        )
        // count segments => count + 1 joints including base and tip
        assertEquals(5, chain.size)
        assertEquals(10f, chain.first().first, 0.001f)
        assertEquals(20f, chain.first().second, 0.001f)
        assertEquals(110f, chain.last().first, 0.001f)
        assertEquals(20f, chain.last().second, 0.001f)
    }

    @Test
    fun boneChain_spacing() {
        val chain = Model3dMath.boneChain(
            count = 4,
            baseX = 0f,
            baseY = 0f,
            length = 100f,
            angleDeg = 0f
        )
        for (i in 0 until chain.size - 1) {
            assertEquals(25f, distance(chain[i], chain[i + 1]), 0.001f)
        }
    }

    @Test
    fun boneChain_spacingAtAngle() {
        val chain = Model3dMath.boneChain(
            count = 5,
            baseX = 1f,
            baseY = 2f,
            length = 50f,
            angleDeg = 60f
        )
        assertEquals(6, chain.size)
        for (i in 0 until chain.size - 1) {
            assertEquals(10f, distance(chain[i], chain[i + 1]), 0.001f)
        }
        // Tip is length away from base
        assertEquals(50f, distance(chain.first(), chain.last()), 0.001f)
    }

    @Test
    fun boneChain_zeroCount_returnsBaseOnly() {
        val chain = Model3dMath.boneChain(0, 3f, 4f, 100f, 45f)
        assertEquals(1, chain.size)
        assertEquals(3f, chain[0].first, 0.001f)
        assertEquals(4f, chain[0].second, 0.001f)
    }

    // --- Bone wave spots ---

    @Test
    fun boneWaveSpots_timesAndCount() {
        val spots = Model3dMath.boneWaveSpots(jointIndex = 1, count = 5)
        assertEquals(6, spots.size)
        assertEquals(
            listOf(0L, 400L, 800L, 1200L, 1600L, 2000L),
            spots.map { it.first }
        )
    }

    @Test
    fun boneWaveSpots_amplitudeGrowsWithJointIndex() {
        fun maxAbs(jointIndex: Int): Float {
            val spots = Model3dMath.boneWaveSpots(jointIndex = jointIndex, count = 6)
            return spots.maxOf { maxOf(abs(it.second), abs(it.third)) }
        }

        val low = maxAbs(0)
        val mid = maxAbs(2)
        val high = maxAbs(5)

        assertTrue("mid ($mid) > low ($low)", mid > low)
        assertTrue("high ($high) > mid ($mid)", high > mid)
        assertTrue("high ($high) > low ($low)", high > low)
    }
}
