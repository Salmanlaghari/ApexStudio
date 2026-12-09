package com.apexstudio.app.data.stabilization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.acos

class GyroMathTest {

    private fun zAngle(q: Quaternion): Float {
        // Rotation magnitude about z for a z-only quaternion.
        val angle = 2f * acos(q.w.coerceIn(-1f, 1f))
        return if (q.z < 0) -angle else angle
    }

    @Test
    fun constantRotationIntegratesToExpectedAngle() {
        val samples = (0 until 100).map { i ->
            GyroSample(i * 10_000L, 0f, 0f, 1f) // 1 rad/s about z, 10 ms apart
        }
        val path = GyroIntegrator.integrate(samples)
        assertEquals(100, path.size)
        // 99 intervals × 0.01 s × 1 rad/s ≈ 0.99 rad.
        assertEquals(0.99f, zAngle(path.last().orientation), 0.02f)
    }

    @Test
    fun stillCameraProducesIdentityTrack() {
        val samples = (0 until 50).map { i -> GyroSample(i * 16_000L, 0f, 0f, 0f) }
        val track = StabilizationAnalyzer.buildTrack(samples, 0.5f)
        assertNotNull(track)
        assertTrue(track!!.isIdentity)
        assertEquals(1f, track.zoom, 0f)
    }

    @Test
    fun fewerThanTwoSamplesProducesNoTrack() {
        assertNull(StabilizationAnalyzer.buildTrack(listOf(GyroSample(0L, 0f, 0f, 1f)), 0.5f))
        assertNull(StabilizationAnalyzer.buildTrack(emptyList(), 0.5f))
    }

    @Test
    fun smoothingReducesCorrectionVariance() {
        // Fast alternating jitter: path wiggles ±; high smoothness must
        // produce a calmer correction track than low smoothness.
        val samples = ArrayList<GyroSample>()
        for (i in 0 until 200) {
            val w = if (i % 2 == 0) 4f else -4f
            samples.add(GyroSample(i * 10_000L, 0f, 0f, w))
        }
        val path = StabilizationAnalyzer.integratePath(samples)
        val rough = StabilizationAnalyzer.trackFromPath(path, 0f)!!
        val smooth = StabilizationAnalyzer.trackFromPath(path, 1f)!!
        fun variance(track: StabilizationTrack): Double {
            val values = track.keyframes.map { it.rotationDeg.toDouble() }
            val mean = values.average()
            return values.sumOf { (it - mean) * (it - mean) } / values.size
        }
        assertTrue(
            "smooth variance ${variance(smooth)} should be < rough ${variance(rough)}",
            variance(smooth) < variance(rough)
        )
    }

    @Test
    fun smoothingWindowGrowsWithSmoothness() {
        assertTrue(
            StabilizationSmoother.windowUsFor(1f) > StabilizationSmoother.windowUsFor(0.5f)
        )
        assertTrue(
            StabilizationSmoother.windowUsFor(0.5f) > StabilizationSmoother.windowUsFor(0f)
        )
        assertEquals(StabilizationSmoother.MIN_WINDOW_US, StabilizationSmoother.windowUsFor(0f))
        assertEquals(StabilizationSmoother.MAX_WINDOW_US, StabilizationSmoother.windowUsFor(1f))
    }

    @Test
    fun decomposePureAxisRotations() {
        val roll = CorrectionComputer.decompose(
            0L, Quaternion.fromAxisAngle(0f, 0f, 1f, (PI / 6).toFloat())
        )
        assertEquals(30f, roll.rotationDeg, 0.1f)
        assertEquals(0f, roll.translateX, 0.001f)
        assertEquals(0f, roll.translateY, 0.001f)

        val yaw = CorrectionComputer.decompose(
            0L, Quaternion.fromAxisAngle(0f, 1f, 0f, (PI / 6).toFloat())
        )
        assertEquals(0f, yaw.rotationDeg, 0.1f)
        assertTrue(yaw.translateX > 0.1f)
        assertEquals(0f, yaw.translateY, 0.001f)
    }

    @Test
    fun transformAtInterpolatesAndClamps() {
        val track = StabilizationTrack(
            listOf(
                StabilizationKeyframe(0L, 0f, 0f, 0f),
                StabilizationKeyframe(1000L, 10f, 0.1f, -0.1f)
            ),
            zoom = 1.1f
        )
        val mid = track.transformAt(500L)
        assertEquals(5f, mid.rotationDeg, 1e-4f)
        assertEquals(0.05f, mid.translateX, 1e-4f)
        assertEquals(0f, track.transformAt(-100L).rotationDeg, 0f)
        assertEquals(10f, track.transformAt(5000L).rotationDeg, 0f)
    }

    @Test
    fun nonFiniteAndStalledSamplesDoNotPoisonPath() {
        val samples = listOf(
            GyroSample(0L, 0f, 0f, 1f),
            GyroSample(0L, 0f, 0f, 1f), // dt = 0
            GyroSample(10_000L, Float.NaN, 0f, 0f),
            GyroSample(20_000L, 0f, 0f, 1f)
        )
        val path = GyroIntegrator.integrate(samples)
        for (o in path) assertTrue(o.orientation.isFinite())
        assertTrue(path.last().orientation.norm() > 0.99f)
    }

    @Test
    fun excessiveCorrectionIsScaledToMaxZoom() {
        // A violent constant-rate spin creates corrections that cannot
        // fit in 15% crop; the track must cap zoom at MAX_ZOOM.
        val samples = (0 until 100).map { i ->
            GyroSample(i * 10_000L, 0f, 0f, if (i < 50) 8f else -8f)
        }
        val track = StabilizationAnalyzer.buildTrack(samples, 0f)
        assertNotNull(track)
        assertTrue(track!!.zoom <= CorrectionComputer.MAX_ZOOM + 1e-4f)
        assertTrue(track.zoom >= 1f)
    }
}
